package com.schoolmanagement.portal.dto;

import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentStatus;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A receipt, as a family sees it.
 *
 * <p>The staff view's {@code notes} is left out: it is the office's own
 * annotation, written for colleagues, not for the family.
 */
public record PortalPayment(
        UUID id,
        String receiptNumber,
        String amount,
        PaymentMethod method,
        String referenceNumber,
        LocalDate paymentDate,
        PaymentStatus status,
        boolean reversal,
        String reversalOfReceipt
) {
}
