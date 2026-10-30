package com.schoolmanagement.portal.account.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * Giving a student a portal login.
 *
 * <p>An email and a starting password (D3); or ({@code phoneOnly}) neither,
 * and the student signs in with a code sent to their own mobile, which the
 * school must have on file (V38). No role and no school -- the endpoint and
 * the caller's token decide both.
 */
public record CreateStudentAccountRequest(

        @Email(message = "Enter a valid email address")
        @Size(max = 255) String email,

        @Size(min = 10, max = 200, message = "Password must be at least 10 characters")
        String initialPassword,

        /** Optional; true means a login that signs in by phone only. */
        Boolean phoneOnly
) {

    /** A login with an email and a starting password. */
    public CreateStudentAccountRequest(String email, String initialPassword) {
        this(email, initialPassword, null);
    }

    /** A login with no email and no password, signing in by phone. */
    public static CreateStudentAccountRequest byPhone() {
        return new CreateStudentAccountRequest(null, null, true);
    }

    @JsonIgnore
    public boolean signsInByPhone() {
        return Boolean.TRUE.equals(phoneOnly);
    }

    /** An email and a password, or -- by phone -- neither. */
    @JsonIgnore
    @AssertTrue(message = "Enter an email and a starting password, or choose sign-in by phone")
    public boolean isConsistentWithMode() {
        boolean hasEmail = email != null && !email.isBlank();
        boolean hasPassword = initialPassword != null && !initialPassword.isBlank();
        return signsInByPhone() ? !hasEmail && !hasPassword : hasEmail && hasPassword;
    }
}
