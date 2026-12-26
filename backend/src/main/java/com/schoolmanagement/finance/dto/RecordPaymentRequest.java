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
        @Valid List<PaymentAllocationRequest> allocations,

        /** Who brought the money (owner, 2026-12-26): printed on the receipt; optional. */
        @Size(max = 120, message = "The name of who brought the money must be at most 120 characters") String receivedFrom
) {
    /** Without who brought the money: online payments, and callers from before 2026-12-26. */
    public RecordPaymentRequest(UUID studentId, BigDecimal amount, PaymentMethod method, String referenceNumber,
                                LocalDate paymentDate, String notes, List<PaymentAllocationRequest> allocations) {
        this(studentId, amount, method, referenceNumber, paymentDate, notes, allocations, null);
    }
}
