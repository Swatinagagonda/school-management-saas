package com.schoolmanagement.people.staff.dto;

import com.schoolmanagement.people.staff.StaffStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Changing a staff member's employment status.
 *
 * <p>A dedicated endpoint rather than a field on the update DTO: resigning or
 * terminating someone is a decision, not an edit, and it also deactivates
 * their login. Giving it its own request makes that auditable.
 */
public record UpdateStaffStatusRequest(
        @NotNull(message = "Status is required") StaffStatus status,
        @Size(max = 255) String reason
) {
}
