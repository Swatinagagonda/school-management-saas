package com.schoolmanagement.iam.auth;

import com.schoolmanagement.iam.auth.dto.AuthenticatedUserResponse;
import com.schoolmanagement.iam.auth.dto.ChangePasswordRequest;
import com.schoolmanagement.iam.auth.dto.LoginRequest;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.iam.auth.dto.RefreshRequest;
import com.schoolmanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authentication endpoints.
 *
 * <p>Pure HTTP translation: bind, validate, delegate, respond. Every decision
 * is made in {@link AuthService}.
 *
 * <p>All responses here carry {@code Cache-Control: no-store}. Tokens must
 * never be written to a browser or proxy cache.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Login, token refresh, logout and password change")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in and receive an access and refresh token pair")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                               HttpServletRequest httpRequest) {
        LoginResponse response = authService.login(
                request, clientIp(httpRequest), httpRequest.getHeader(HttpHeaders.USER_AGENT));

        return noStore().body(response);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Exchange a refresh token for a new pair; the old token is revoked")
    public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody RefreshRequest request,
                                                 HttpServletRequest httpRequest) {
        LoginResponse response = authService.refresh(
                request.refreshToken(), clientIp(httpRequest),
                httpRequest.getHeader(HttpHeaders.USER_AGENT));

        return noStore().body(response);
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke the supplied refresh token")
    public ResponseEntity<Void> logout(@RequestBody(required = false) RefreshRequest request) {
        authService.logout(request == null ? null : request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @Operation(summary = "The currently authenticated user, with roles and permissions")
    public ResponseEntity<AuthenticatedUserResponse> me(
            @AuthenticationPrincipal UserPrincipal principal) {
        return noStore().body(authService.currentUser(principal));
    }

    @PostMapping("/change-password")
    @Operation(summary = "Change your own password; all other sessions are revoked")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                               @AuthenticationPrincipal UserPrincipal principal) {
        authService.changePassword(principal.getId(), request);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity.BodyBuilder noStore() {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store");
    }

    /**
     * Best-effort client IP, for the session audit trail.
     *
     * <p>{@code X-Forwarded-For} is client-controlled and therefore spoofable.
     * It is recorded for diagnostics only and must never be used for an
     * authorisation decision.
     */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            return first.length() > 45 ? first.substring(0, 45) : first;
        }
        return request.getRemoteAddr();
    }
}
