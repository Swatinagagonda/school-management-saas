package com.schoolmanagement.dashboard.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * The dashboard's money: what came in and went out today, this month and this
 * financial year, what is owed, and the last twelve months for the charts.
 *
 * <p>Amounts are strings to the paisa, as everywhere else in the API, so the
 * browser never adds money up in floating point.
 *
 * @param today         the school's own today, in its timezone
 * @param yearStart     the first day of the financial year (1 April)
 * @param netThisMonth  fees collected minus expenses this month: a cash
 *                      difference, deliberately not called profit
 * @param unpaidInvoices invoices with something still to pay
 * @param months        oldest first, ending with this month
 */
public record MoneyFigures(
        LocalDate today,
        LocalDate yearStart,
        Period income,
        Period expenses,
        String netThisMonth,
        long unpaidInvoices,
        String outstanding,
        List<Month> months
) {

    public record Period(String today, String month, String year) {
    }

    /**
     * @param month    yyyy-MM
     * @param income   fees collected in the month (reversals subtract)
     * @param expenses spent in the month
     * @param billed   fees for the month (by billing month), void excluded
     * @param paid     of {@code billed}, what has been paid
     * @param unpaid   of {@code billed}, what is still owed
     */
    public record Month(String month, String income, String expenses,
                        String billed, String paid, String unpaid) {
    }
}
