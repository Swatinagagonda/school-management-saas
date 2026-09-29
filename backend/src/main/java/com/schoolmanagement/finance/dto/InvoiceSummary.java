package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.InvoiceStatus;

import java.time.LocalDate;
import java.util.UUID;

/** An invoice as a row in a list: narrower than the detail view on purpose. */
public record InvoiceSummary(
        UUID id,
        String invoiceNumber,
        UUID studentId,
        String studentName,
        String admissionNumber,
        String billingPeriod,
        LocalDate dueDate,
        String discountAmount,
        /** Late fee added to the invoice; zero until a late-fee rule applies one. */
        String fineAmount,
        String netAmount,
        String paidAmount,
        String balanceAmount,
        InvoiceStatus status,
        /** An accountant cleared the late fee; the late-fee run leaves it at zero. */
        boolean fineWaived
) {
}
