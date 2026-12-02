package com.schoolmanagement.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * The campus the signed-in person is limited to, if any (owner, 2026-12-01: "Admin of" one campus, for schools with
 * branches). The one central place every campus limit asks: it is read with the person's permissions on every
 * request (see {@link AuthenticatedUserLoader}) and carried on their {@link UserPrincipal}.
 *
 * <p>Empty for everyone who sees every campus: the principal, the Super Admin, an "All campuses" admin, and every
 * other role.
 */
@Component
public class CampusLock {

    /** The campus this request is limited to, or empty for all campuses. */
    public Optional<Long> campusId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            return Optional.ofNullable(principal.getCampusId());
        }
        return Optional.empty();
    }

    public boolean isLimited() {
        return campusId().isPresent();
    }
}
