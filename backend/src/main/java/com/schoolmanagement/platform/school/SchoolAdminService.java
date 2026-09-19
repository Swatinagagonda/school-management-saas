package com.schoolmanagement.platform.school;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.school.dto.SchoolResponse;
import com.schoolmanagement.platform.school.dto.UpdateSchoolRequest;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public SchoolAdminService(SchoolRepository schoolRepository) {
        this.schoolRepository = schoolRepository;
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
        school.setLogoUrl(request.logoUrl());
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
