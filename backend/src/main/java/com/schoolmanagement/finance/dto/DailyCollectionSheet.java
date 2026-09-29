package com.schoolmanagement.finance.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * One day's money, for handing over cash at closing time.
 *
 * <p>Split by who took it and by how it was paid, so each person at the
 * counter can count their own cash against their own line. A reversal
 * recorded that day appears as a negative receipt and reduces the totals.
 *
 * @param byMethod method name to total, e.g. {@code CASH -> "12500.00"}
 */
public record DailyCollectionSheet(
        LocalDate date,
        int receiptCount,
        String total,
        Map<String, String> byMethod,
        List<CollectorTotal> collectors,
        List<PaymentResponse> receipts
) {

    /** @param name null when the payment has no recorded user */
    public record CollectorTotal(
            String name,
            int receiptCount,
            String total,
            Map<String, String> byMethod
    ) {
    }
}
