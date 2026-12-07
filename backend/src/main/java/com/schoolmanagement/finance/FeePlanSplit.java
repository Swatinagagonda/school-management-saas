package com.schoolmanagement.finance;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Splitting a yearly amount into a plan's parts (owner, 2026-12-07). Pure arithmetic, no database.
 *
 * <p>Every part is the amount divided by the number of parts, rounded down to the paisa; the last part takes what
 * is left over, so the parts always add up to exactly the amount. Money is BigDecimal throughout.
 */
public final class FeePlanSplit {

    private FeePlanSplit() {
    }

    /** {@code amount} in {@code parts} parts, the leftover in the last. */
    public static List<BigDecimal> split(BigDecimal amount, int parts) {
        if (parts < 1) {
            throw new IllegalArgumentException("At least one part");
        }
        BigDecimal each = amount.divide(BigDecimal.valueOf(parts), 2, RoundingMode.DOWN);
        List<BigDecimal> result = new ArrayList<>(parts);
        BigDecimal given = BigDecimal.ZERO;
        for (int i = 0; i < parts - 1; i++) {
            result.add(each);
            given = given.add(each);
        }
        result.add(amount.subtract(given));
        return result;
    }

    /**
     * When each part of a plan falls due, as a month: Monthly from the school year's first month, one a month;
     * Two terms in the two term months; Yearly in the first month.
     */
    public static List<YearMonth> months(FeePlan plan, YearMonth first, int billingMonths, YearMonth term1, YearMonth term2) {
        return switch (plan) {
            case MONTHLY -> {
                List<YearMonth> months = new ArrayList<>();
                for (int i = 0; i < billingMonths; i++) {
                    months.add(first.plusMonths(i));
                }
                yield months;
            }
            case TWO_TERMS -> List.of(term1, term2);
            case YEARLY -> List.of(first);
            case OWN -> throw new IllegalArgumentException("An own plan has its own months");
        };
    }
}
