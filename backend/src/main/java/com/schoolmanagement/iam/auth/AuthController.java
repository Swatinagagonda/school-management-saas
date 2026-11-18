package com.schoolmanagement.iam.auth;

import com.schoolmanagement.iam.auth.dto.AuthenticatedUserResponse;
import com.schoolmanagement.iam.auth.dto.ChangePasswordRequest;
import com.schoolmanagement.iam.auth.dto.DemoSignInRequest;
import com.schoolmanagement.iam.auth.dto.ForgotPasswordRequest;
import com.schoolmanagement.iam.auth.dto.LoginRequest;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.iam.auth.dto.MessageResponse;
import com.schoolmanagement.iam.auth.dto.RefreshRequest;
import com.schoolmanagement.iam.auth.dto.ResetPasswordRequest;
import com.schoolmanagement.iam.password.PasswordResetService;
import com.schoolmanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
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
@Tag(name = "Authentication", description = "Login, token refresh, logout, password change and reset")
public class AuthController {

    /** Said whatever happened, so the reply never reveals which addresses have accounts. */
    static final String RESET_REQUESTED =
            "If that email belongs to an account, a link to reset the password is on its way. "
                    + "It expires soon, so use it promptly.";

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final SignInLimits limits;
    private final DemoSignInService demoSignIn;

    public AuthController(AuthService authService, PasswordResetService passwordResetService,
                          SignInLimits limits, DemoSignInService demoSignIn) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.limits = limits;
        this.demoSignIn = demoSignIn;
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in and receive an access and refresh token pair")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                               HttpServletRequest httpRequest) {
        LoginResponse response = limits.failuresLimited("login-failed", httpRequest, () -> authService.login(
                request, clientIp(httpRequest), httpRequest.getHeader(HttpHeaders.USER_AGENT)));

        return noStore().body(response);
    }

    @PostMapping("/platform/login")
    @Operation(summary = "Super Admin sign-in: platform accounts only; school accounts sign in at /login")
    public ResponseEntity<LoginResponse> platformLogin(@Valid @RequestBody LoginRequest request,
                                                       HttpServletRequest httpRequest) {
        LoginResponse response = limits.failuresLimited("login-failed", httpRequest, () -> authService.login(
                request, clientIp(httpRequest), httpRequest.getHeader(HttpHeaders.USER_AGENT), true));

        return noStore().body(response);
    }

    @PostMapping("/demo")
    @Operation(summary = "Open the read-only demo school as its Principal, a Teacher or a Parent; no password")
    public ResponseEntity<LoginResponse> demo(@Valid @RequestBody DemoSignInRequest request,
                                              HttpServletRequest httpRequest) {
        limits.demoSignIn(httpRequest);
        return noStore().body(demoSignIn.signIn(request.role(), clientIp(httpRequest),
                httpRequest.getHeader(HttpHeaders.USER_AGENT)));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Exchange a refresh token for a new pair; the old token is revoked")
    public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody RefreshRequest request,
                                                 HttpServletRequest httpRequest) {
        LoginResponse response = limits.failuresLimited("refresh-failed", httpRequest, () -> authService.refresh(
                request.refreshToken(), clientIp(httpRequest),
                httpRequest.getHeader(HttpHeaders.USER_AGENT)));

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

    @PostMapping("/forgot-password")
    @Operation(summary = "Email a one-time password-reset link; always answers the same way")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request,
                                                          HttpServletRequest httpRequest) {
        limits.passwordReset("forgot-password", httpRequest);
        passwordResetService.requestReset(request.email(), clientIp(httpRequest));
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new MessageResponse(RESET_REQUESTED));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "Choose a new password with an emailed link; every session is signed out")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request,
                                              HttpServletRequest httpRequest) {
        limits.passwordReset("reset-password", httpRequest);
        passwordResetService.resetWithLink(request.token(), request.newPassword());
        return ResponseEntity.noContent().header(HttpHeaders.CACHE_CONTROL, "no-store").build();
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
