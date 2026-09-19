package com.schoolmanagement.iam.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Change the authenticated user's own password.
 *
 * <p>The current password is required even though the caller is already
 * authenticated: it proves the person at the keyboard is the account holder
 * and not someone who walked up to an unlocked screen.
 */
public record ChangePasswordRequest(

        @NotBlank(message = "Current password is required")
        String currentPassword,

        @NotBlank(message = "New password is required")
        @Size(min = 10, max = 200, message = "Password must be at least 10 characters")
        String newPassword
) {
}
