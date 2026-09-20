package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Money received at the counter (FEE-8, FEE-9).
 *
 * <p>Leaving {@code allocations} empty settles the student's oldest
 * outstanding invoices first, which is what a clerk taking a round sum
 * actually wants. Supplying them allocates explicitly, and the service then
 * requires the parts to sum exactly to the payment.
 */
public record RecordPaymentRequest(
        @NotNull(message = "Student is required") UUID studentId,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "A payment must be greater than zero")
        BigDecimal amount,

        @NotNull(message = "Method is required") PaymentMethod method,

        @Size(max = 80) String referenceNumber,

        /** Defaults to today when omitted. */
        LocalDate paymentDate,

        @Size(max = 500) String notes,

        /** Empty means "oldest first, automatically". */
        @Valid List<PaymentAllocationRequest> allocations
) {
}
