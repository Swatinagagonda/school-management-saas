package com.schoolmanagement.exams.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * A whole subject grid saved in one request (EXM-3).
 *
 * <p>One request per paper rather than one per student. Entering marks is a
 * single act by the teacher, so it is a single transaction: forty separate
 * requests could half-succeed and leave a grid nobody can trust.
 *
 * <p>Re-saving updates in place, guaranteed by {@code uq_exam_results}.
 */
public record SaveMarksRequest(
        @NotNull(message = "Paper is required") UUID scheduleId,

        @NotEmpty(message = "At least one mark must be entered")
        @Size(max = 500, message = "A grid cannot exceed 500 students")
        @Valid List<MarkEntry> marks
) {
}
