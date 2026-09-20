package com.schoolmanagement.exams.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/** One paper (EXM-2). */
public record ExamScheduleRequest(
        @NotNull(message = "Class is required") UUID classId,

        @NotNull(message = "Subject is required") UUID subjectId,

        @NotNull(message = "Exam date is required") LocalDate examDate,

        LocalTime startTime,

        LocalTime endTime,

        @NotNull(message = "Maximum marks is required")
        @DecimalMin(value = "0.01", message = "Maximum marks must be greater than zero")
        BigDecimal maxMarks,

        @NotNull(message = "Passing marks is required")
        @DecimalMin(value = "0.00", message = "Passing marks cannot be negative")
        BigDecimal passingMarks,

        @Size(max = 60) String room
) {
}
