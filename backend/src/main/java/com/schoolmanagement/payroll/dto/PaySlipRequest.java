package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.finance.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** How and when an issued slip was paid. */
public record PaySlipRequest(
        @NotNull(message = "Enter the date it was paid") LocalDate paidOn,
        @NotNull(message = "Choose how it was paid") PaymentMethod method,
        @Size(max = 80, message = "The reference can be at most 80 characters") String reference
) {
}
