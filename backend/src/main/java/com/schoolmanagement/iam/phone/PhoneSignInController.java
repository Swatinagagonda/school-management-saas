package com.schoolmanagement.iam.phone;

import com.schoolmanagement.iam.auth.SignInLimits;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.iam.phone.dto.PhoneSignInDtos.ChooseAccountRequest;
import com.schoolmanagement.iam.phone.dto.PhoneSignInDtos.SendCodeRequest;
import com.schoolmanagement.iam.phone.dto.PhoneSignInDtos.SendCodeResponse;
import com.schoolmanagement.iam.phone.dto.PhoneSignInDtos.VerifyCodeRequest;
import com.schoolmanagement.iam.phone.dto.PhoneSignInDtos.VerifyCodeResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Signing in with a mobile number and a code, for parents and students.
 * Public, like /auth/login, and limited per connection on top of each
 * number's own limits; a wrong code counts as a failed sign-in.
 */
@RestController
@RequestMapping("/api/v1/auth/phone")
@Tag(name = "Phone sign-in", description = "Parents and students sign in with a code sent to their mobile")
public class PhoneSignInController {

    private final PhoneSignInService service;
    private final SignInLimits limits;

    public PhoneSignInController(PhoneSignInService service, SignInLimits limits) {
        this.service = service;
        this.limits = limits;
    }

    @PostMapping("/send-code")
    @Operation(summary = "Send a 6-digit code; the answer is the same whether or not the number has a login")
    public ResponseEntity<SendCodeResponse> sendCode(@Valid @RequestBody SendCodeRequest request,
                                                     HttpServletRequest http) {
        limits.phoneCode(http);
        return ResponseEntity.ok(service.send(request.phone(), clientIp(http)));
    }

    @PostMapping("/verify")
    @Operation(summary = "Check the code: signed in, or the logins to choose from")
    public ResponseEntity<VerifyCodeResponse> verify(@Valid @RequestBody VerifyCodeRequest request,
                                                     HttpServletRequest http) {
        return ResponseEntity.ok(limits.failuresLimited("phone-code-failed", http, () -> service.verify(
                request.phone(), request.code(), clientIp(http), http.getHeader(HttpHeaders.USER_AGENT))));
    }

    @PostMapping("/choose")
    @Operation(summary = "Sign in to the chosen login, after a right code")
    public ResponseEntity<LoginResponse> choose(@Valid @RequestBody ChooseAccountRequest request,
                                                HttpServletRequest http) {
        return ResponseEntity.ok(limits.failuresLimited("phone-code-failed", http, () -> service.choose(
                request.choiceToken(), request.accountId(), clientIp(http), http.getHeader(HttpHeaders.USER_AGENT))));
    }

    /** As AuthController: for the session's audit trail only, never a decision. */
    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            return first.length() > 45 ? first.substring(0, 45) : first;
        }
        return request.getRemoteAddr();
    }
}
