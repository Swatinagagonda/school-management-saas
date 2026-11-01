package com.schoolmanagement.finance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

/** One slice of a payment, against one invoice. */
public record PaymentAllocationRequest(
        @NotNull(message = "Fee bill is required") UUID invoiceId,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "An allocation must be greater than zero")
        BigDecimal amount
) {
}
