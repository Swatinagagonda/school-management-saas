package com.schoolmanagement.exams.dto;

import com.schoolmanagement.exams.ExamType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * An assessment event (EXM-1).
 *
 * <p>No session id: an exam always belongs to the school's current session,
 * for the same reason enrolment and invoicing do. Letting a client name the
 * session would put re-opening a closed year one request away.
 */
public record ExamRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 120) String name,

        @NotNull(message = "Type is required") ExamType examType,

        @DecimalMin(value = "0.00", message = "Weightage cannot be negative")
        @DecimalMax(value = "100.00", message = "Weightage cannot exceed 100")
        BigDecimal weightage,

        @NotNull(message = "Start date is required") LocalDate startDate,

        @NotNull(message = "End date is required") LocalDate endDate
) {
}
