package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.LateFeeMode;

import java.time.LocalDate;
import java.util.List;

/**
 * One or more fee vouchers ready to print, sharing one letterhead.
 *
 * <p>No barcode, by the owner's decision: a parent pays at the counter, at the
 * bank using the printed account details, or by UPI using the printed ID.
 */
public record VoucherSheet(
        Letterhead school,
        BankDetails bank,
        LateFeeTerms lateFee,
        /** Free text the school prints on every voucher; null if none. */
        String voucherNote,
        List<Voucher> vouchers
) {

    /** Every field is optional; a school fills in what it uses. */
    public record BankDetails(
            String bankName,
            String accountName,
            String accountNumber,
            String ifsc,
            String branch,
            String upiId
    ) {
    }

    /** The school's rule, so the voucher can explain it in words. */
    public record LateFeeTerms(
            LateFeeMode mode,
            String amount,
            int graceDays,
            /** Null when there is no cap. */
            String max
    ) {
    }

    /**
     * One invoice as a voucher.
     *
     * @param amountInWords  the balance in words; null outside rupees
     * @param lateFrom       the first day a late fee is charged; null when none will be
     *                       (no rule, exempt, waived, or the invoice is already late)
     * @param amountAfterDue the balance on {@code lateFrom}; null in the same cases
     */
    public record Voucher(
            InvoiceResponse invoice,
            String sectionName,
            String rollNumber,
            String amountInWords,
            LocalDate lateFrom,
            String amountAfterDue
    ) {
    }
}
