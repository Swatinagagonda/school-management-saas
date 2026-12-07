package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.FeePlan;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.Set;

/**
 * The school's payment plans (owner, 2026-12-07): which are allowed, the default, the number of billing months for
 * Monthly, and the two term due dates for Two terms. Used only by class fee lists with yearly amounts.
 */
public record PlanSettings(
        @NotEmpty(message = "Allow at least one plan") Set<FeePlan> allowed,
        @NotNull(message = "Choose the default plan") FeePlan defaultPlan,
        @Min(value = 1, message = "Billing months run from 1 to 12") @Max(value = 12, message = "Billing months run from 1 to 12")
        int billingMonths,
        LocalDate term1Due,
        LocalDate term2Due
) {
}
