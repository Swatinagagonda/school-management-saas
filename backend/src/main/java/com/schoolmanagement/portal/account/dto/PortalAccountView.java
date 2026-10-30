package com.schoolmanagement.portal.account.dto;

import java.time.Instant;

/**
 * A portal login, as the school's administrator sees it.
 *
 * <p>No internal id, no user UUID, no password hash. Actions on the account
 * are addressed through the guardian or student it belongs to, so the API
 * never needs to hand out a handle to the account itself.
 *
 * @param email              the sign-in email, or null for a phone-only login
 * @param phoneOnly          for a phone-only login, the number it signs in with,
 *                           masked ("+91 ******1111"); null for an email login
 * @param enabled            whether it can use the portal right now: active,
 *                           and still holding its portal role
 * @param mustChangePassword still holding the password the school set
 * @param alsoStaff          the same login is a member of staff's (D2); revoking
 *                           it removes only portal access
 * @param lastLoginAt        when it last signed in, or null if never
 */
public record PortalAccountView(
        String email,
        String phoneOnly,
        boolean enabled,
        boolean mustChangePassword,
        boolean alsoStaff,
        Instant lastLoginAt
) {
}
