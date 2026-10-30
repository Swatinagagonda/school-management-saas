package com.schoolmanagement.platform.school;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.common.storage.ImagePreparer;
import com.schoolmanagement.common.storage.StoredFiles;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.common.storage.SignatureInk;
import com.schoolmanagement.platform.school.dto.SchoolResponse;
import com.schoolmanagement.platform.school.dto.UpdateSchoolRequest;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;

/**
 * Reading and editing the caller's own school profile.
 *
 * <p>Every method resolves the school from {@link TenantContext} rather than
 * from a parameter. There is no method here that takes a school id, so there
 * is no way to ask about a school other than your own -- the safety is
 * structural rather than a check that could be forgotten.
 *
 * <p>{@code schools} is not under row-level security (a school is not inside a
 * tenant, it *is* the tenant), so this is one of the few services where the
 * tenant scoping is genuinely the service's own responsibility.
 */
@Service
public class SchoolAdminService {

    private static final Logger log = LoggerFactory.getLogger(SchoolAdminService.class);

    private final SchoolRepository schoolRepository;
    private final FileStorage fileStorage;
    private final StoredFiles storedFiles;

    public SchoolAdminService(SchoolRepository schoolRepository, FileStorage fileStorage, StoredFiles storedFiles) {
        this.schoolRepository = schoolRepository;
        this.fileStorage = fileStorage;
        this.storedFiles = storedFiles;
    }

    /** A logo's bytes and the type they were checked to be. */
    public record Logo(byte[] content, String contentType) {
    }

    /**
     * Replaces the school's logo.
     *
     * <p>The type is decided from the file's own bytes -- PNG, JPEG or WebP --
     * never from its name or the type the browser claimed. It is re-saved as a
     * PNG, which keeps transparency and drops any metadata.
     */
    @Transactional
    public SchoolResponse uploadLogo(byte[] content) {
        ImagePreparer.Prepared logo = ImagePreparer.prepare(content, ImagePreparer.Use.LOGO, "logo");

        School school = loadCurrentSchool();
        String previous = school.getLogoUrl();

        String key = fileStorage.store(school.getId(), "logo", logo.type().extension(), logo.content());
        school.setLogoUrl(key);
        School saved = schoolRepository.save(school);
        storedFiles.replaced(school.getId(), key, previous);
        log.info("School {} logo replaced", school.getId());
        return SchoolResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Optional<Logo> logo() {
        School school = loadCurrentSchool();
        String key = school.getLogoUrl();
        if (key == null) {
            return Optional.empty();
        }
        return fileStorage.read(school.getId(), key)
                .flatMap(bytes -> ImageType.fromKey(key).map(type -> new Logo(bytes, type.contentType())));
    }

    /**
     * Replaces the principal's signature, printed on student ID cards. Checked
     * and cleaned like the logo, and kept as a PNG so a transparent
     * background stays transparent.
     */
    @Transactional
    public SchoolResponse uploadSignature(byte[] content) {
        ImagePreparer.Prepared signature = ImagePreparer.prepare(content, ImagePreparer.Use.SIGNATURE, "signature");

        School school = loadCurrentSchool();
        String previous = school.getSignatureUrl();
        String key = fileStorage.store(school.getId(), "signature", signature.type().extension(), signature.content());
        school.setSignatureUrl(key);
        School saved = schoolRepository.save(school);
        storedFiles.replaced(school.getId(), key, previous);
        log.info("School {} principal's signature replaced", school.getId());
        return SchoolResponse.from(saved);
    }

    /**
     * The signature as it prints: ink only. One uploaded before signatures
     * were cleaned is cleaned here too, so the office sees what the cards show.
     */
    @Transactional(readOnly = true)
    public Optional<Logo> signature() {
        School school = loadCurrentSchool();
        String key = school.getSignatureUrl();
        if (key == null) {
            return Optional.empty();
        }
        return fileStorage.read(school.getId(), key).map(SchoolAdminService::inkOnly);
    }

    private static Logo inkOnly(byte[] stored) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(stored));
            if (image == null) {
                return new Logo(stored, "image/png");
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(SignatureInk.cleanAndTrim(image), "png", out);
            return new Logo(out.toByteArray(), "image/png");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Transactional
    public SchoolResponse removeSignature() {
        School school = loadCurrentSchool();
        String key = school.getSignatureUrl();
        school.setSignatureUrl(null);
        School saved = schoolRepository.save(school);
        storedFiles.removed(school.getId(), key);
        return SchoolResponse.from(saved);
    }

    @Transactional
    public SchoolResponse removeLogo() {
        School school = loadCurrentSchool();
        String key = school.getLogoUrl();
        school.setLogoUrl(null);
        School saved = schoolRepository.save(school);
        storedFiles.removed(school.getId(), key);
        return SchoolResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public SchoolResponse getCurrentSchool() {
        return SchoolResponse.from(loadCurrentSchool());
    }

    @Transactional
    public SchoolResponse updateCurrentSchool(UpdateSchoolRequest request) {
        School school = loadCurrentSchool();

        school.setName(request.name());
        school.setEmail(request.email());
        school.setPhone(request.phone());
        school.setAddress(request.address());
        school.setCity(request.city());
        school.setCountry(request.country());
        // The logo is not part of the profile form: it has its own upload, and
        // a profile save must never clear it.
        school.setTimezone(request.timezone());
        school.setCurrency(request.currency());
        school.setLocale(request.locale());

        if (request.settings() != null) {
            school.setSettings(request.settings().toSettings());
        }

        log.info("School {} profile updated", school.getId());
        return SchoolResponse.from(schoolRepository.save(school));
    }

    /**
     * The school named by the current tenant.
     *
     * <p>{@code TenantContext.require()} throws rather than returning a
     * default, because a school-admin operation with no tenant is a bug, not
     * an empty result.
     */
    private School loadCurrentSchool() {
        Long schoolId = TenantContext.require();
        return schoolRepository.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
    }
}
