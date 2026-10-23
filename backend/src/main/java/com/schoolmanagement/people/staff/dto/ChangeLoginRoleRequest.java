package com.schoolmanagement.people.staff.dto;

import com.schoolmanagement.iam.account.RoleAllowList;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * The role a staff member's sign-in should hold instead of the one it has.
 *
 * <p>The pattern is the first refusal of anything outside
 * {@link RoleAllowList#STAFF}; the service checks the list again.
 */
public record ChangeLoginRoleRequest(
        @NotBlank(message = "Choose a role")
        @Pattern(regexp = RoleAllowList.STAFF_PATTERN, message = RoleAllowList.STAFF_MESSAGE)
        String roleCode
) {
}
