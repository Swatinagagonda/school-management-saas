package com.schoolmanagement.people.staff.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Creating a sign-in account for a staff member.
 *
 * <p>The administrator sets an initial password because email delivery does
 * not exist yet: an invitation link would have nowhere to go. The account is
 * flagged {@code mustChangePassword}, so the administrator's chosen value is
 * replaced by the employee's own on first use rather than persisting as a
 * shared secret.
 *
 * <p>The password is never logged, never returned, and stored only as a
 * BCrypt hash.
 */
public record CreateLoginRequest(

        @NotBlank(message = "Email is required for a login account")
        @Email(message = "Enter a valid email address")
        @Size(max = 255) String email,

        /**
         * Length is the only rule. Composition requirements push people
         * towards predictable patterns without adding real entropy.
         */
        @NotBlank(message = "An initial password is required")
        @Size(min = 10, max = 200, message = "Password must be at least 10 characters")
        String initialPassword,

        /**
         * Which system role the account gets.
         *
         * <p>Constrained to the roles a school may grant. SUPER_ADMIN is
         * excluded deliberately: a school administrator must not be able to
         * mint a platform operator.
         */
        @NotBlank(message = "Role is required")
        @Pattern(regexp = "^(SCHOOL_ADMIN|TEACHER|ACCOUNTANT|STAFF)$",
                message = "Role must be one of SCHOOL_ADMIN, TEACHER, ACCOUNTANT or STAFF")
        String roleCode
) {
}
