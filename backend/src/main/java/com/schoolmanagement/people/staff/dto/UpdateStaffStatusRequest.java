package com.schoolmanagement.people.staff.dto;

import java.time.LocalDate;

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
        @Size(max = 255) String reason,
        /**
         * The last working day, for Resigned or Terminated (owner, 2026-12-16, V85); today when not given. Sent again
         * with the same status, it only sets the date (for someone who left before the date was kept).
         */
        LocalDate lastWorkingDay
) {

    public UpdateStaffStatusRequest(StaffStatus status, String reason) {
        this(status, reason, null);
    }
}
