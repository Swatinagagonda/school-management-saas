package com.schoolmanagement.finance;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * The late-fee arithmetic, with no database in sight.
 *
 * <p>Kept pure so every case -- the grace period, the cap, the first late day
 * -- can be checked directly, and so the voucher's "amount after the due
 * date" line and the nightly run can never disagree: both ask this class.
 *
 * <p>Days are counted <em>after</em> the grace period. With a due date of the
 * 10th and 5 grace days, the 15th is still free and the 16th is the first
 * late day.
 *
 * @param max the most one invoice can be fined; null means no cap
 */
public record LateFeeRule(LateFeeMode mode, BigDecimal amount, int graceDays, BigDecimal max) {

    public static final LateFeeRule NONE = new LateFeeRule(LateFeeMode.NONE, BigDecimal.ZERO, 0, null);

    public LateFeeRule {
        mode = mode == null ? LateFeeMode.NONE : mode;
        amount = amount == null ? BigDecimal.ZERO : amount;
        graceDays = Math.max(0, graceDays);
    }

    public boolean isActive() {
        return mode != LateFeeMode.NONE && amount.signum() > 0;
    }

    /** The first date on which a fine is charged for an invoice due on {@code dueDate}. */
    public LocalDate firstLateDay(LocalDate dueDate) {
        return dueDate.plusDays(graceDays + 1L);
    }

    /** The fine an invoice due on {@code dueDate} carries on {@code asOf}. */
    public BigDecimal fineOn(LocalDate dueDate, LocalDate asOf) {
        if (!isActive()) {
            return BigDecimal.ZERO;
        }
        long lateDays = ChronoUnit.DAYS.between(dueDate, asOf) - graceDays;
        if (lateDays <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal fine = mode == LateFeeMode.FIXED
                ? amount
                : amount.multiply(BigDecimal.valueOf(lateDays));
        return capped(fine);
    }

    /** The fine on the first late day: what a voucher prints as the late amount. */
    public BigDecimal firstDayFine() {
        return isActive() ? capped(amount) : BigDecimal.ZERO;
    }

    private BigDecimal capped(BigDecimal fine) {
        BigDecimal result = max == null ? fine : fine.min(max);
        return result.setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
