package com.schoolmanagement.iam.auth.dto;

import java.util.List;
import java.util.UUID;

/**
 * The authenticated user, as returned by login and by /auth/me.
 *
 * <p>Contains no password hash, no token, and no internal database id. The
 * frontend uses permissions to decide which navigation and actions to render;
 * the backend independently enforces the same permissions, because anything
 * the client decides can be bypassed.
 */
public record AuthenticatedUserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String fullName,
        List<String> roles,
        List<String> permissions,
        UUID schoolId,
        String schoolName,
        /** ISO 4217 code the school keeps its books in; the client formats money with it. */
        String schoolCurrency,
        boolean platformUser,
        boolean mustChangePassword,
        /**
         * Where to fetch the school's logo, for the menu and portal headers:
         * {@code GET /settings/school/logo?v=…}, the version changing with each
         * upload so an old logo is never shown from cache. Null without one.
         */
        String schoolLogoUrl,
        /**
         * Linked to a staff record: someone who works here. False for an
         * office-only account, which has no "own" leave to ask for.
         */
        boolean staffMember,
        /**
         * Signed in to the read-only demo school (2026-11-09): the app shows
         * "Demo school: look around, nothing is saved" and a way out.
         */
        boolean demoSchool,
        /**
         * "Admin of" one campus (2026-12-01): the campus a branch admin is limited to, so the app fixes the campus
         * picker to it. Null for everyone who sees every campus.
         */
        UUID campusId,
        /**
         * Decides the school's leave (owner, 2026-12-07): the principal, or an admin in a school with no principal.
         * The menu shows "Leave requests" to an admin only then.
         */
        boolean decidesLeave
) {
}
