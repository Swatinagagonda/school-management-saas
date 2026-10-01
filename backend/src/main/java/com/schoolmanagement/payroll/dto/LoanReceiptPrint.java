package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.dto.Letterhead;

import java.time.LocalDate;

/**
 * What a printed loan repayment receipt shows. Laid out like a fee receipt.
 *
 * @param amountInWords  null when the school does not keep its books in rupees
 * @param receivedByName who recorded it; null if that account is gone
 * @param leftAfter      what was left on the loan once this repayment was made
 */
public record LoanReceiptPrint(
        Letterhead school,
        String receiptNumber,
        LocalDate paidOn,
        String staffName,
        String employeeNumber,
        String designation,
        String loanNumber,
        String loanAmount,
        String amount,
        String amountInWords,
        PaymentMethod method,
        String reference,
        String receivedByName,
        String leftAfter
) {
}
