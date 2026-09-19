package com.schoolmanagement.iam.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Login credentials.
 *
 * <p>No password-strength rules here on purpose: the policy applies when a
 * password is SET, not when it is checked. Rejecting a short password at login
 * would tell an attacker their guess was too short to be the real one.
 */
public record LoginRequest(

        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(max = 200, message = "Password must be at most 200 characters")
        String password
) {
}
