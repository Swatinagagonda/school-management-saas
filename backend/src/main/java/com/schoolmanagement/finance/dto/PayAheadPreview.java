package com.schoolmanagement.finance.dto;

/**
 * What paying ahead would cover (owner, 2026-12-26), worked out before any bill is made.
 *
 * @param fromMonth    the first month billed ahead, "2027-01"; null when no bill is needed
 * @param toMonth      the last month billed ahead; null when no bill is needed
 * @param monthsAhead  how many months are billed ahead
 * @param totalToPay   what the family would owe in all once those bills are made
 * @param yearCovered  true when every month of the school year with fees due would then be billed
 */
public record PayAheadPreview(
        String fromMonth,
        String toMonth,
        int monthsAhead,
        String totalToPay,
        boolean yearCovered
) {
}
