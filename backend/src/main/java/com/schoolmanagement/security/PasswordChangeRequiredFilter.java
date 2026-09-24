package com.schoolmanagement.security;

import com.schoolmanagement.common.error.ApiError;
import com.schoolmanagement.common.error.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.Set;

/**
 * Holds an account to its temporary password until it is replaced.
 *
 * <p>Every account an administrator creates -- staff or portal -- starts with
 * a password the administrator chose, so until the holder replaces it someone
 * else knows it. While {@code must_change_password} is set, a signed-in
 * account may only identify itself, change its password, refresh or sign out;
 * everything else is refused with {@code 403 PASSWORD_CHANGE_REQUIRED}, which
 * the frontend can recognise and route to the change-password screen.
 *
 * <p>Applies to everyone, staff included (D4). The flag is read from the
 * principal, which is loaded from the database on every request, so the
 * change takes effect on the very next request after the password is changed.
 *
 * <p>Public endpoints are never refused, even when the request carries a
 * flagged account's token: a browser holding an old token must still be able
 * to sign in again. Unauthenticated requests pass straight through, and a
 * protected one is refused by the authorisation layer with 401, as before.
 *
 * <p>Deliberately not a {@code @Component}. Spring Boot registers every
 * {@code Filter} bean with the servlet container as well as wherever it is
 * placed in the security chain; this one is constructed by
 * {@code SecurityConfig} so it runs in exactly one place, after the JWT has
 * been turned into a principal and before authorisation.
 */
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    /**
     * The only endpoints an account with a temporary password may use.
     *
     * <p>Exact paths, compared after Spring Security's firewall has rejected
     * encoded slashes, path parameters and dot segments -- so a variant such
     * as a trailing slash is simply not on the list, and is refused.
     */
    static final Set<String> ALLOWED_PATHS = Set.of(
            "/api/v1/auth/me",
            "/api/v1/auth/change-password",
            "/api/v1/auth/logout",
            "/api/v1/auth/refresh");

    private final ObjectMapper objectMapper;
    private final RequestMatcher publicEndpoints;

    /**
     * @param publicEndpoints the endpoints the security configuration makes
     *                        public; never refused here
     */
    public PasswordChangeRequiredFilter(ObjectMapper objectMapper, RequestMatcher publicEndpoints) {
        this.objectMapper = objectMapper;
        this.publicEndpoints = publicEndpoints;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        if (mustChangePassword()
                && !ALLOWED_PATHS.contains(pathOf(request))
                && !publicEndpoints.matches(request)) {
            refuse(request, response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static boolean mustChangePassword() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && principal.isMustChangePassword();
    }

    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        return contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)
                ? uri.substring(contextPath.length())
                : uri;
    }

    private void refuse(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");

        ApiError error = new ApiError(Instant.now(), HttpServletResponse.SC_FORBIDDEN,
                ErrorCode.PASSWORD_CHANGE_REQUIRED,
                "Change your temporary password to continue", request.getRequestURI(), null, null);
        response.getWriter().write(objectMapper.writeValueAsString(error));
    }
}
