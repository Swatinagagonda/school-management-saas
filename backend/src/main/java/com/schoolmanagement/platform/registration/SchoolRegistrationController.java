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

    public SchoolRegistrationController(SchoolRegistrationService registrationService, SignInLimits limits) {
        this.registrationService = registrationService;
        this.limits = limits;
    }

    @PostMapping("/register-school")
    @Operation(summary = "Create a school, its first administrator, a default campus and session")
    public ResponseEntity<RegisterSchoolResponse> register(
            @Valid @RequestBody RegisterSchoolRequest request, HttpServletRequest http) {
        // Per address (review pass 2, finding 2); a daily cap is planned before launch.
        limits.registration(http);
        return ResponseEntity.status(201).body(registrationService.register(request));
    }
}
