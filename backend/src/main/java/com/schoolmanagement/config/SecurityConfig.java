package com.schoolmanagement.config;

import com.schoolmanagement.common.error.ApiError;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.security.PasswordChangeRequiredFilter;
import com.schoolmanagement.security.jwt.JwtAuthenticationFilter;
import com.schoolmanagement.security.jwt.JwtProperties;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * Security configuration.
 *
 * <p>The central rule is <strong>deny by default</strong>: a handful of
 * endpoints are explicitly public and everything else -- including every
 * endpoint written in a future phase -- requires authentication without anyone
 * having to remember to protect it. The opposite arrangement, where endpoints
 * are public unless secured, fails the moment someone forgets.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Endpoints anyone may call, signed in or not.
     *
     * <p>Named once because two things need the same list: the authorisation
     * rules below, and {@link PasswordChangeRequiredFilter}, which must not
     * stand between an account and signing in again.
     */
    static final String[] PUBLIC_ENDPOINTS = {
            "/api/v1/auth/login",
            "/api/v1/auth/platform/login",
            // The read-only demo school (2026-11-09): demo accounts only, rate-limited.
            "/api/v1/auth/demo",
            // The main page's Plans section (2026-11-09): names, limits, features; no prices.
            "/api/v1/public/plans",
            "/api/v1/auth/refresh",
            "/api/v1/auth/register-school",
            "/api/v1/auth/forgot-password",
            "/api/v1/auth/reset-password",
            "/api/v1/auth/phone/send-code",
            "/api/v1/auth/phone/verify",
            "/api/v1/auth/phone/choose",
            "/api/v1/system/info",
            // Online fee payment (STEP 2C-b): the parent's pay page and the
            // gateway's webhook. Rate-limited; the webhook acts only on a
            // correctly signed message.
            "/api/v1/public/pay/**",
            "/api/v1/public/payments/razorpay/webhook/*",
            // The landing page's book-a-demo form. Rate limited per address,
            // validated, and it answers with a fixed thank-you.
            "/api/v1/public/demo-requests",
            // A school's apply link for job candidates (2026-12-16): the link's
            // code is the key; rate limited, a spam trap, and it shows only the
            // school, its open posts and its notice.
            "/api/v1/public/apply/**",
            "/actuator/health", "/actuator/health/**"};

    /** API documentation, public only where it is enabled at all. */
    static final String[] DOCUMENTATION_ENDPOINTS = {
            "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"};

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CorsProperties corsProperties;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
                          CorsProperties corsProperties,
                          ObjectMapper objectMapper) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.corsProperties = corsProperties;
        this.objectMapper = objectMapper;
    }

    /**
     * BCrypt with strength 12.
     *
     * <p>BCrypt is intentionally slow, and the strength is a work factor: each
     * increment doubles the cost. 12 keeps a login at roughly a quarter of a
     * second while making offline cracking of a leaked hash table expensive.
     * The salt is generated per password and stored inside the hash, so two
     * users with the same password get different hashes.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Disabled because the API is stateless and carries no session
                // cookie: there is no ambient credential for a third-party site
                // to ride on, which is the only thing CSRF protects against.
                // This stops being true if we ever move tokens into cookies,
                // and the decision must be revisited then.
                .csrf(csrf -> csrf.disable())

                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                // No HttpSession at all. Every request authenticates itself.
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .headers(headers -> headers
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                        .contentTypeOptions(contentType -> {
                        })
                        .httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(true)
                                .maxAgeInSeconds(31_536_000))
                        .referrerPolicy(referrer -> referrer.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter
                                        .ReferrerPolicy.SAME_ORIGIN)))

                .authorizeHttpRequests(auth -> auth
                        // --- Public ---
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()

                        // API documentation, and only where it is enabled.
                        .requestMatchers(DOCUMENTATION_ENDPOINTS).permitAll()

                        // Browsers send a credential-free OPTIONS preflight.
                        .requestMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()

                        // --- Everything else ---
                        .anyRequest().authenticated())

                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(this::writeUnauthorized)
                        .accessDeniedHandler(this::writeForbidden))

                // Runs before the username/password filter so a valid token
                // authenticates the request before form login is considered.
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)

                // Straight after the token becomes a principal, before any
                // authorisation: an account still holding an administrator-
                // chosen password may do nothing but replace it (D4).
                .addFilterAfter(new PasswordChangeRequiredFilter(objectMapper, publicEndpoints()),
                        JwtAuthenticationFilter.class);

        return http.build();
    }

    /** The public endpoints, as a matcher the password-change filter can ask. */
    private static RequestMatcher publicEndpoints() {
        PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
        List<RequestMatcher> matchers = new java.util.ArrayList<>();
        Arrays.stream(PUBLIC_ENDPOINTS).map(paths::matcher).forEach(matchers::add);
        Arrays.stream(DOCUMENTATION_ENDPOINTS).map(paths::matcher).forEach(matchers::add);
        matchers.add(paths.matcher(org.springframework.http.HttpMethod.OPTIONS, "/**"));
        return new OrRequestMatcher(matchers);
    }

    /**
     * 401: not authenticated.
     *
     * <p>Written by hand so the body matches the {@link ApiError} envelope the
     * rest of the API returns. Spring's default is an empty body, which would
     * force the frontend to special-case authentication failures.
     */
    private void writeUnauthorized(jakarta.servlet.http.HttpServletRequest request,
                                   HttpServletResponse response,
                                   org.springframework.security.core.AuthenticationException exception)
            throws java.io.IOException {
        writeError(response, HttpServletResponse.SC_UNAUTHORIZED, ErrorCode.TOKEN_INVALID,
                "Authentication is required to access this resource", request.getRequestURI());
    }

    /** 403: authenticated, but lacking the required permission. */
    private void writeForbidden(jakarta.servlet.http.HttpServletRequest request,
                                HttpServletResponse response,
                                org.springframework.security.access.AccessDeniedException exception)
            throws java.io.IOException {
        writeError(response, HttpServletResponse.SC_FORBIDDEN, ErrorCode.ACCESS_DENIED,
                "You do not have permission to perform this action", request.getRequestURI());
    }

    private void writeError(HttpServletResponse response, int status, ErrorCode code,
                            String message, String path) throws java.io.IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");

        ApiError error = new ApiError(Instant.now(), status, code, message, path, null, null);
        response.getWriter().write(objectMapper.writeValueAsString(error));
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        // X-Cards, X-Pages and X-Logo-Check: the totals and the logo check beside an ID card preview.
        configuration.setExposedHeaders(List.of("Location", "X-Cards", "X-Pages", "X-Logo-Check"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
