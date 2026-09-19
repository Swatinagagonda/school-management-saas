package com.schoolmanagement.platform.registration.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Self-service school signup.
 *
 * <p>Syntactic rules live here; rules that need the database (is this
 * subdomain taken?) live in the service, because a DTO cannot answer them.
 */
public record RegisterSchoolRequest(

        @NotBlank(message = "School name is required")
        @Size(max = 150, message = "School name must be at most 150 characters")
        String schoolName,

        /**
         * Must be a valid DNS label, since it becomes part of a hostname.
         * The same rule is a CHECK constraint on the table: the database is
         * the last line of defence, not the only one.
         */
        @NotBlank(message = "Subdomain is required")
        @Size(min = 3, max = 63, message = "Subdomain must be between 3 and 63 characters")
        @Pattern(regexp = "^[a-z0-9]([a-z0-9-]*[a-z0-9])?$",
                message = "Subdomain may contain only lowercase letters, digits and hyphens, "
                        + "and cannot start or end with a hyphen")
        String subdomain,

        @NotBlank(message = "Administrator first name is required")
        @Size(max = 80) String adminFirstName,

        @NotBlank(message = "Administrator last name is required")
        @Size(max = 80) String adminLastName,

        @NotBlank(message = "Administrator email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 255) String adminEmail,

        /**
         * Length is the only rule enforced here. Composition rules (a digit, a
         * symbol, mixed case) push users towards predictable patterns without
         * meaningfully increasing entropy; length is what actually helps.
         */
        @NotBlank(message = "Password is required")
        @Size(min = 10, max = 200, message = "Password must be at least 10 characters")
        String password,

        String planCode,
        String timezone,
        String currency
) {
    public String planCodeOrDefault() {
        return planCode == null || planCode.isBlank() ? "FREE" : planCode.toUpperCase();
    }
}
