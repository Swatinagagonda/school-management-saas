package com.schoolmanagement.iam.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Choose a new password with the token from an emailed link. */
public record ResetPasswordRequest(

        @NotBlank(message = "The reset link is incomplete")
        @Size(max = 200, message = "The reset link is invalid")
        String token,

        @NotBlank(message = "New password is required")
        @Size(min = 10, max = 200, message = "Password must be at least 10 characters")
        String newPassword
) {
}
