package com.schoolmanagement.finance;

/** Where a payment stands. */
public enum PaymentStatus {

    COMPLETED,
    /** A cheque not yet cleared. Recorded, but not counted as collected. */
    PENDING,
    FAILED,
    /**
     * Undone by a compensating entry (FEE-12).
     *
     * <p>A REVERSED payment still counts towards collections in a date range:
     * its negative twin is summed alongside it and the two cancel. Excluding
     * it would leave the -5,000 without its +5,000 and report a loss on money
     * that was merely refunded. See {@code PaymentRepository}.
     */
    REVERSED
}
