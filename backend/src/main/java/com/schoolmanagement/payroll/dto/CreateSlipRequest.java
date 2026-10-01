package com.schoolmanagement.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

/**
 * One person's slip for a month, whatever their status: the way to pay
 * someone who left during the month.
 */
public record CreateSlipRequest(
        @NotNull(message = "Choose a staff member") UUID staffId,
        @NotBlank(message = "Choose a month")
        @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "The month must look like 2026-10")
        String period
) {
}
