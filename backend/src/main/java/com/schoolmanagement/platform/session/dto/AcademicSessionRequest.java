package com.schoolmanagement.platform.session.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record AcademicSessionRequest(
        @NotBlank(message = "Session name is required")
        @Size(max = 40) String name,

        @NotNull(message = "Start date is required") LocalDate startDate,
        @NotNull(message = "End date is required") LocalDate endDate
) {
}
