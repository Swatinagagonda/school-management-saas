package com.schoolmanagement.people.student.dto;

import com.schoolmanagement.people.student.StudentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Changing a student's status.
 *
 * <p>A dedicated endpoint rather than a field on the update DTO: graduating or
 * withdrawing a student is a decision, not an edit, and giving it its own
 * request makes it auditable and separately permissioned.
 */
public record UpdateStudentStatusRequest(
        @NotNull(message = "Status is required") StudentStatus status,
        @Size(max = 255) String reason,
        /** The day they left, when marking a student as left; today if not given. */
        LocalDate leftOn
) {
    /** A status change with no leaving date: today is used when the student is marked as left. */
    public UpdateStudentStatusRequest(StudentStatus status, String reason) {
        this(status, reason, null);
    }
}
