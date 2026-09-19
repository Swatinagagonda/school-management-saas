package com.schoolmanagement.platform.registration.dto;

import java.util.UUID;

/**
 * Confirmation of a successful signup.
 *
 * <p>Returns no token deliberately: registration and authentication are
 * separate steps, so the new administrator signs in through the normal login
 * path and every session is created by one code path.
 */
public record RegisterSchoolResponse(
        UUID schoolId,
        String schoolName,
        String subdomain,
        String planCode,
        UUID adminUserId,
        String adminEmail,
        String message
) {
}
