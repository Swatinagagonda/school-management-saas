package com.schoolmanagement.finance;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * How money leaves this module.
 *
 * <p>Every monetary value in the API is a JSON <strong>string</strong> with
 * exactly two decimal places. A JSON number would be parsed as a double by
 * most clients, losing precisely the accuracy that {@code BigDecimal} and
 * {@code NUMERIC(12,2)} exist to preserve.
 *
 * <p>The fixed scale matters as much as the type. Values read from the
 * database arrive as "5000.00", but a {@code COALESCE(SUM(...), 0)} over no
 * rows and a {@code BigDecimal.ZERO} accumulator both render as "0" -- so the
 * same field could come back as "0" or "0.00" depending on whether any rows
 * matched. Anything comparing those strings, or showing them side by side,
 * would see an inconsistency the ledger does not actually have.
 *
 * <p>Public, though it began package-private: the reports module formats the
 * same amounts for CSV and must not carry its own copy of the rule. A second
 * formatter is how an export ends up disagreeing with the screen it was
 * exported from.
 */
public final class Money {

    private Money() {
        // Utility.
    }

    /** Serialises an amount as a fixed two-decimal string; null becomes "0.00". */
    public static String format(BigDecimal amount) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;
        // HALF_UP, matching what a person doing this on paper does. Values
        // from the database already have scale 2, so this only normalises
        // accumulators and SQL zeros.
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** For genuinely optional amounts, where null means "not set" rather than zero. */
    public static String formatNullable(BigDecimal amount) {
        return amount == null ? null : format(amount);
    }
}
