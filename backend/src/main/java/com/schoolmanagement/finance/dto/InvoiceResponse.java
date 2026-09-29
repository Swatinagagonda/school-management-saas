package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.InvoiceStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * One invoice (FEE-7).
 *
 * <p>Every amount is a JSON string. A JSON number would be parsed as a double
 * by most clients, which is exactly the precision loss the whole module is
 * built to avoid.
 */
public record InvoiceResponse(
        UUID id,
        String invoiceNumber,
        UUID studentId,
        String studentName,
        String admissionNumber,
        String className,
        String billingPeriod,
        LocalDate issueDate,
        LocalDate dueDate,
        String grossAmount,
        String discountAmount,
        String fineAmount,
        String netAmount,
        String paidAmount,
        String balanceAmount,
        InvoiceStatus status,
        String voidReason,
        boolean fineWaived,
        /** Why the late fee was waived; null unless it was. */
        String fineWaiveReason,
        List<InvoiceItemResponse> items
) {
}
