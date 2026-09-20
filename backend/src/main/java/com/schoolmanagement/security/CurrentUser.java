package com.schoolmanagement.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Who is making this request.
 *
 * <p>A single place that reaches into the {@link SecurityContextHolder}, so
 * services can stamp {@code recorded_by}, {@code approved_by} and
 * {@code received_by} without each one re-implementing the same unwrap and
 * instanceof check.
 *
 * <p>Everything here returns an {@link Optional} or null rather than throwing.
 * A background job or a test legitimately has no principal, and an audit stamp
 * is not worth failing an otherwise valid financial write over -- the column is
 * nullable for exactly that reason.
 */
@Component
public class CurrentUser {

    /** The authenticated user's database id, or null when unauthenticated. */
    public Long id() {
        return principal().map(UserPrincipal::getId).orElse(null);
    }

    public Optional<UserPrincipal> principal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            return Optional.empty();
        }
        return Optional.of(principal);
    }

    /** Whether the caller holds a permission, for checks no annotation can express. */
    public boolean has(String permission) {
        return principal()
                .map(principal -> principal.getPermissions().contains(permission))
                .orElse(false);
    }
}
