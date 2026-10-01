package com.schoolmanagement.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** A month, "2026-10": for generating or issuing a whole month. */
public record PayPeriodRequest(
        @NotBlank(message = "Choose a month")
        @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "The month must look like 2026-10")
        String period
) {
}
