package com.schoolmanagement.academics.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Adds a subject to a class's curriculum for the current session. */
public record ClassSubjectRequest(
        @NotNull(message = "Subject is required") UUID subjectId,

        @Min(value = 1, message = "Maximum marks must be at least 1")
        int maxMarks,

        @Min(value = 0, message = "Passing marks cannot be negative")
        int passingMarks,

        boolean elective
) {
}
