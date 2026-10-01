package com.schoolmanagement.payroll.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A loan request. Give either the monthly instalment or the number of months;
 * from a number of months the instalment is the amount divided by it,
 * rounded up to the rupee, so the loan is repaid within those months.
 *
 * @param startPeriod the first month whose salary repays it, "2026-10"
 */
public record CreateLoanRequest(
        @NotNull(message = "Choose a staff member") UUID staffId,
        @NotNull(message = "Enter the amount")
        @DecimalMin(value = "1.00", message = "The amount must be at least 1")
        @Digits(integer = 10, fraction = 2, message = "The amount may have at most 2 decimal places")
        BigDecimal amount,
        @DecimalMin(value = "1.00", message = "The instalment must be at least 1")
        @Digits(integer = 10, fraction = 2, message = "The instalment may have at most 2 decimal places")
        BigDecimal instalment,
        @Min(value = 1, message = "Repay over at least 1 month")
        @Max(value = 120, message = "Repay over at most 120 months") Integer months,
        @NotBlank(message = "Choose the first month to deduct")
        @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])", message = "The month must look like 2026-10") String startPeriod,
        @NotBlank(message = "Give a reason")
        @Size(max = 255, message = "The reason can be at most 255 characters") String reason
) {
}
