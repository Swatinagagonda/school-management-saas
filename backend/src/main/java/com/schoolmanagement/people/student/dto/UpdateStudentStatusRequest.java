package com.schoolmanagement.people.student.dto;

import com.schoolmanagement.people.student.StudentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Changing a student's status.
 *
 * <p>A dedicated endpoint rather than a field on the update DTO: graduating or
 * withdrawing a student is a decision, not an edit, and giving it its own
 * request makes it auditable and separately permissioned.
 */
public record UpdateStudentStatusRequest(
        @NotNull(message = "Status is required") StudentStatus status,
        @Size(max = 255) String reason
) {
}
