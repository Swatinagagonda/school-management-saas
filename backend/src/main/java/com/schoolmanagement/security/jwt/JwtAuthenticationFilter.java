package com.schoolmanagement.security.jwt;

import com.schoolmanagement.security.AuthenticatedUserLoader;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Authenticates a request from its {@code Authorization: Bearer} header.
 *
 * <p>Order of operations matters and is deliberate:
 *
 * <ol>
 *   <li>Verify the signature. Nothing in the token is trusted before this.</li>
 *   <li>Load the user, to pick up role and status changes made after the token
 *       was issued.</li>
 *   <li>Publish the authentication into the security context.</li>
 * </ol>
 *
 * <p>An invalid token is not an error here. The filter leaves the context
 * unauthenticated and lets the authorisation layer decide, which keeps the 401
 * response in exactly one place.
 *
 * <p>This class carries <strong>no</strong> {@code @Transactional} annotation.
 * See {@link AuthenticatedUserLoader} for why that would break startup.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final AuthenticatedUserLoader userLoader;

    public JwtAuthenticationFilter(JwtService jwtService, AuthenticatedUserLoader userLoader) {
        this.jwtService = jwtService;
        this.userLoader = userLoader;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {

        extractToken(request)
                .flatMap(jwtService::tryParse)
                .ifPresent(claims -> authenticate(claims, request));

        filterChain.doFilter(request, response);
    }

    private void authenticate(Claims claims, HttpServletRequest request) {
        // Already authenticated by an earlier filter: do not override.
        if (SecurityContextHolder.getContext().getAuthentication() != null) {
            return;
        }

        Long userId = claims.get(JwtService.CLAIM_USER_ID, Long.class);
        if (userId == null) {
            return;
        }
        Long tokenSchoolId = claims.get(JwtService.CLAIM_SCHOOL_ID, Long.class);

        // Loaded under the token's school, which is signed and verified above,
        // so the loader's transaction publishes it to PostgreSQL and the rows
        // it must check -- a student account's student -- are visible. runAs
        // restores the empty context afterwards; TenantContextFilter sets the
        // request's tenant from the principal later, as it always has.
        Optional<UserPrincipal> maybePrincipal = tokenSchoolId == null
                ? userLoader.load(userId, null)
                : TenantContext.runAs(tokenSchoolId, () -> userLoader.load(userId, tokenSchoolId));
        if (maybePrincipal.isEmpty()) {
            return;
        }

        UserPrincipal principal = maybePrincipal.get();
        var authentication = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private Optional<String> extractToken(HttpServletRequest request) {
        String header = request.getHeader(AUTH_HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return Optional.empty();
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? Optional.empty() : Optional.of(token);
    }
}
