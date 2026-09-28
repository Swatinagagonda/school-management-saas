package com.schoolmanagement.platform.school;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.platform.school.dto.SchoolResponse;
import com.schoolmanagement.platform.school.dto.UpdateSchoolRequest;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    /** Big enough for a crisp logo on a printed page; small enough to load instantly. */
    static final int MAX_LOGO_BYTES = 2 * 1024 * 1024;

    private final SchoolRepository schoolRepository;
    private final FileStorage fileStorage;

    public SchoolAdminService(SchoolRepository schoolRepository, FileStorage fileStorage) {
        this.schoolRepository = schoolRepository;
        this.fileStorage = fileStorage;
    }

    /** A logo's bytes and the type they were checked to be. */
    public record Logo(byte[] content, String contentType) {
    }

    /**
     * Replaces the school's logo.
     *
     * <p>The type is decided from the file's own bytes -- PNG, JPEG or WebP --
     * never from its name or the type the browser claimed.
     */
    @Transactional
    public SchoolResponse uploadLogo(byte[] content) {
        if (content == null || content.length == 0) {
            throw new BusinessRuleException("Choose an image to upload");
        }
        if (content.length > MAX_LOGO_BYTES) {
            throw new BusinessRuleException("The logo must be 2 MB or smaller");
        }
        ImageType type = ImageType.detect(content)
                .orElseThrow(() -> new BusinessRuleException("The logo must be a PNG, JPEG or WebP image"));

        School school = loadCurrentSchool();
        String previous = school.getLogoUrl();

        school.setLogoUrl(fileStorage.store(school.getId(), "logo", type.extension(), content));
        School saved = schoolRepository.save(school);

        if (previous != null) {
            fileStorage.delete(school.getId(), previous);
        }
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

    @Transactional
    public SchoolResponse removeLogo() {
        School school = loadCurrentSchool();
        String key = school.getLogoUrl();
        school.setLogoUrl(null);
        School saved = schoolRepository.save(school);
        if (key != null) {
            fileStorage.delete(school.getId(), key);
        }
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
