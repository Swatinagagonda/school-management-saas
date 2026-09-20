package com.schoolmanagement.people.enrollment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Places a student in a section for the current session.
 *
 * <p>No session id: the enrolment always targets the school's current session.
 * Letting a client name the session would make back-dating someone into a
 * closed year a single request away, and every downstream module (attendance,
 * fees, results) assumes the current session anyway.
 */
public record EnrollmentRequest(
        @NotNull(message = "Student is required") UUID studentId,

        @NotNull(message = "Section is required") UUID sectionId,

        /** Optional; unique within the section when given. */
        @Size(max = 20, message = "Roll number cannot exceed 20 characters")
        String rollNumber,

        /** Defaults to today when omitted. */
        LocalDate enrolledOn
) {
}
