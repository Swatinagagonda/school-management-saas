package com.schoolmanagement.finance.dto;

/**
 * Everything a printed receipt shows.
 *
 * @param className        the payer's class this session; null if not enrolled
 * @param amountInWords    "Rupees ... Only"; null when the school does not bill in rupees
 */
public record ReceiptPrint(
        Letterhead school,
        PaymentResponse payment,
        String className,
        String sectionName,
        String rollNumber,
        String amountInWords
) {
}
