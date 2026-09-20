package com.schoolmanagement.exams.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record GradeBandRequest(
        @NotBlank(message = "Grade is required")
        @Size(max = 5) String grade,

        @NotNull(message = "Minimum percentage is required")
        @DecimalMin(value = "0.00") @DecimalMax(value = "100.00")
        BigDecimal minPercentage,

        @NotNull(message = "Maximum percentage is required")
        @DecimalMin(value = "0.00") @DecimalMax(value = "100.00")
        BigDecimal maxPercentage,

        @DecimalMin(value = "0.00", message = "Grade point cannot be negative")
        BigDecimal gradePoint,

        @Size(max = 60) String remarks,

        boolean passing
) {
}
