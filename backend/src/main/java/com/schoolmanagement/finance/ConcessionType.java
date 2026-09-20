package com.schoolmanagement.finance;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** How a concession reduces a charge (FEE-3). */
public enum ConcessionType {

    /** A share of the charge: 25 means 25%. */
    PERCENTAGE,

    /** A flat amount off, in the school's currency. */
    FIXED;

    /**
     * The discount this concession produces against an amount.
     *
     * <p>Never returns more than the amount itself: a fixed concession larger
     * than the charge would otherwise produce a negative line, and the
     * database CHECK would reject the whole invoice.
     *
     * <p>Rounded HALF_UP to two places, which is what a person doing this on
     * paper does, and applied per line so the invoice total is the sum of what
     * each line actually shows.
     */
    public BigDecimal discountOn(BigDecimal amount, BigDecimal value) {
        BigDecimal raw = switch (this) {
            case PERCENTAGE -> amount.multiply(value)
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            case FIXED -> value;
        };
        return raw.min(amount).max(BigDecimal.ZERO);
    }
}
