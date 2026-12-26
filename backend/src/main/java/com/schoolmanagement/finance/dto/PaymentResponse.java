package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** A receipt (FEE-10). Negative amounts are reversals (FEE-12). */
public record PaymentResponse(
        UUID id,
        String receiptNumber,
        UUID studentId,
        String studentName,
        String admissionNumber,
        String amount,
        PaymentMethod method,
        String referenceNumber,
        LocalDate paymentDate,
        PaymentStatus status,
        boolean reversal,
        String reversalOfReceipt,
        String notes,
        /** Who took the money at the counter; null for payments with no recorded user. */
        String receivedByName,
        List<PaymentAllocationResponse> allocations,
        /** Who brought the money (owner, 2026-12-26); null when not recorded. */
        String receivedFrom
) {
}
