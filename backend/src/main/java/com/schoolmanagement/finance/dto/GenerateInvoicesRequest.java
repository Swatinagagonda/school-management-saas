package com.schoolmanagement.finance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Bulk invoice generation for a billing period (FEE-4).
 *
 * <p>Scope narrows from the whole school down: omit both ids to bill everyone,
 * give a class to bill one grade, give a section to bill one register.
 *
 * <p>Re-running for the same period is safe (FEE-5) -- already-invoiced
 * students are skipped, and the unique constraint backs that up if two runs
 * race.
 */
public record GenerateInvoicesRequest(
        /** '2026-09'. The period an invoice belongs to, not a date. */
        @NotBlank(message = "Billing period is required")
        @Pattern(regexp = "^\\d{4}-\\d{2}$",
                message = "Billing period must look like 2026-09")
        String billingPeriod,

        @NotNull(message = "Issue date is required") LocalDate issueDate,

        /** Optional: bill one class only. */
        UUID classId,

        /** Optional: bill one section only. Narrower than classId when both are given. */
        UUID sectionId
) {
}
