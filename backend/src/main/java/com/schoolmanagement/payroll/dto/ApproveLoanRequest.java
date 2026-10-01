package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.finance.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Approving a loan, and how the money was handed over. */
public record ApproveLoanRequest(
        @NotNull(message = "Enter the date the money was handed over") LocalDate disbursedOn,
        @NotNull(message = "Choose how it was handed over") PaymentMethod method,
        @Size(max = 80, message = "The reference can be at most 80 characters") String reference
) {
}
