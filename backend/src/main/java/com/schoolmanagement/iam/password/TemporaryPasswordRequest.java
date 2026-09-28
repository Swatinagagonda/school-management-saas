package com.schoolmanagement.iam.password;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * An administrator's reset of someone else's password.
 *
 * <p>The owner must replace it at their next sign-in, so it only has to
 * survive being read out or copied once.
 */
public record TemporaryPasswordRequest(

        @NotBlank(message = "A temporary password is required")
        @Size(min = 10, max = 200, message = "Password must be at least 10 characters")
        String temporaryPassword
) {
}
