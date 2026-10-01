package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.finance.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Money paid back by hand, outside salary. */
public record LoanRepaymentRequest(
        @NotNull(message = "Enter the amount")
        @DecimalMin(value = "0.01", message = "The amount must be more than zero")
        @Digits(integer = 10, fraction = 2, message = "The amount may have at most 2 decimal places")
        BigDecimal amount,
        @NotNull(message = "Enter the date it was paid") LocalDate paidOn,
        @NotNull(message = "Choose how it was paid") PaymentMethod method,
        @Size(max = 80, message = "The reference can be at most 80 characters") String reference
) {
}
