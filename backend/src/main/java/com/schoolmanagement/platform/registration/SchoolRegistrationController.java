package com.schoolmanagement.platform.registration;

import com.schoolmanagement.iam.auth.SignInLimits;
import com.schoolmanagement.platform.registration.dto.RegisterSchoolRequest;
import com.schoolmanagement.platform.registration.dto.RegisterSchoolResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Self-service school signup.
 *
 * <p>Public by necessity: a prospective customer has no account yet. It is
 * therefore rate-limited at the edge and creates a TRIAL tenant only.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Registration", description = "Self-service school signup")
public class SchoolRegistrationController {

    private final SchoolRegistrationService registrationService;
    private final SignInLimits limits;
    /**
     * Closed by default (owner, 2026-12-07, "a"): the provider adds schools and their principals from Super Admin.
     * {@code app.registration.open=true} opens it again, as the test profile does for the older tests.
     */
    private final boolean open;

    public SchoolRegistrationController(SchoolRegistrationService registrationService, SignInLimits limits,
                                        @org.springframework.beans.factory.annotation.Value("${app.registration.open:false}") boolean open) {
        this.registrationService = registrationService;
        this.limits = limits;
        this.open = open;
    }

    @PostMapping("/register-school")
    @Operation(summary = "Create a school, its first administrator, a default campus and session")
    public ResponseEntity<RegisterSchoolResponse> register(
            @Valid @RequestBody RegisterSchoolRequest request, HttpServletRequest http) {
        if (!open) {
            throw new RegistrationClosed();
        }
        // Per address (review pass 2, finding 2); a daily cap is planned before launch.
        limits.registration(http);
        return ResponseEntity.status(201).body(registrationService.register(request));
    }

    /** 403: schools are added by the provider (owner, 2026-12-07). */
    static class RegistrationClosed extends com.schoolmanagement.common.error.ApiException {
        RegistrationClosed() {
            super(org.springframework.http.HttpStatus.FORBIDDEN, com.schoolmanagement.common.error.ErrorCode.ACCESS_DENIED,
                    "New schools are added by EasyFlowSchool. Please contact us to get started.");
        }
    }
}
