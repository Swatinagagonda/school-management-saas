package com.schoolmanagement.tenant;

import com.schoolmanagement.security.UserPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Establishes the tenant for the request. Isolation LAYER 2.
 *
 * <p>Runs AFTER authentication, because the tenant is read from the
 * authenticated principal -- which in turn came from a signature-verified JWT
 * claim. Nothing here trusts the request itself.
 *
 * <p>The {@code finally} block is not optional. Servlet containers pool
 * threads, so a ThreadLocal left populated would be inherited by whichever
 * request runs next on that thread, handing it the previous tenant's data.
 * That is one of the few bugs in this codebase that would be both silent and
 * catastrophic.
 */
@Component
@Order(TenantContextFilter.ORDER)
public class TenantContextFilter extends OncePerRequestFilter {

    /** After Spring Security's filter chain, so a principal already exists. */
    public static final int ORDER = org.springframework.core.Ordered.LOWEST_PRECEDENCE - 100;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        try {
            currentPrincipal().ifPresent(principal -> {
                // Platform operators belong to no school and get no tenant, so
                // tenant-scoped queries return nothing for them by default.
                if (principal.getSchoolId() != null) {
                    TenantContext.set(principal.getSchoolId());
                }
            });

            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private java.util.Optional<UserPrincipal> currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(principal);
    }
}
