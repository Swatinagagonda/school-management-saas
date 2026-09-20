package com.schoolmanagement.people.assignment.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Makes a teacher responsible for one subject in one section.
 *
 * <p>The session is not a parameter, for the same reason it is not one on
 * enrolment: this row grants access to a register, and access is always
 * granted for the year currently in progress.
 */
public record TeacherAssignmentRequest(
        @NotNull(message = "Teacher is required") UUID staffId,

        @NotNull(message = "Section is required") UUID sectionId,

        @NotNull(message = "Subject is required") UUID subjectId
) {
}
