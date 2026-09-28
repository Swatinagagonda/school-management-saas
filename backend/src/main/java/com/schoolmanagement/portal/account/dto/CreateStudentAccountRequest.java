package com.schoolmanagement.portal.account.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Giving a student a portal login.
 *
 * <p>An email is required (D3): sign-in is by email, and a made-up username
 * would mean changing how every login is validated. No role and no school --
 * the endpoint and the caller's token decide both.
 */
public record CreateStudentAccountRequest(

        @NotBlank(message = "Email is required for a student login")
        @Email(message = "Enter a valid email address")
        @Size(max = 255) String email,

        @NotBlank(message = "An initial password is required")
        @Size(min = 10, max = 200, message = "Password must be at least 10 characters")
        String initialPassword
) {
}
