package com.schoolmanagement.finance.dto;

import java.util.List;
import java.util.UUID;

/**
 * Admission step 3, Fees (owner, 2026-12-07): what a just-admitted student's first fee bill holds, from their
 * class's fee list, before it is made. Once made, {@code existing} is that bill and nothing is made again.
 *
 * @param billingPeriod the month billed, '2026-12'
 * @param className     the class whose fee list is used
 * @param lines         each fee item: amount, discount and what is left to pay
 * @param existing      the bill already made for this month, or null
 */
public record FirstBillPreview(
        String billingPeriod,
        String className,
        List<Line> lines,
        String totalAmount,
        String discountAmount,
        String netAmount,
        InvoiceSummary existing,
        /** A yearly-amount list and a student who joined mid-year: "Billed from December: 4 of 10 months". */
        String planNote
) {

    /** One fee item: one-time items (an admission fee) are billed on the student's first bill only. */
    public record Line(UUID feeHeadId, String name, String amount, String discount, String net, boolean oneTime) {
    }
}
