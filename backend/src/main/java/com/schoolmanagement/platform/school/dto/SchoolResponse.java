package com.schoolmanagement.platform.school.dto;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * A school, as its own administrator sees it.
 *
 * <p>Exposes the UUID, never the sequential id, and no plan pricing: what a
 * school pays is a platform concern shown on a billing screen, not part of
 * its profile.
 */
public record SchoolResponse(
        UUID id,
        /** The permanent school ID, SCH001 (owner, 2026-11-07). */
        String schoolId,
        String name,
        String code,
        String subdomain,
        SchoolStatus status,
        Instant trialEndsAt,
        String email,
        String phone,
        String address,
        String city,
        String country,
        String logoUrl,
        /** Where the office fetches the principal's signature (school:configure only), or null. */
        String signatureUrl,
        String timezone,
        String currency,
        String locale,
        SchoolSettingsDto settings
) {
    public static SchoolResponse from(School school) {
        return new SchoolResponse(
                school.getUuid(), school.getSchoolId(), school.getName(), school.getCode(), school.getSubdomain(),
                school.getStatus(), school.getTrialEndsAt(), school.getEmail(), school.getPhone(),
                school.getAddress(), school.getCity(), school.getCountry(), logoPath(school.getLogoUrl()),
                com.schoolmanagement.common.storage.ImageUpload.apiPath("/settings/school/signature",
                        school.getSignatureUrl()),
                school.getTimezone(), school.getCurrency(), school.getLocale(),
                SchoolSettingsDto.from(school.getSettings()));
    }

    /**
     * Where the client fetches the logo, relative to the API root -- never the
     * storage key itself. The {@code v} parameter changes with every upload,
     * so a cached old logo is never shown after a new one.
     */
    private static String logoPath(String storageKey) {
        return com.schoolmanagement.common.storage.ImageUpload.apiPath("/settings/school/logo", storageKey);
    }
}
