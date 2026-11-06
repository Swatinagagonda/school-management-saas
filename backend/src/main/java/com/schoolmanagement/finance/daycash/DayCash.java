package com.schoolmanagement.finance.daycash;

import java.time.LocalDate;
import java.util.List;

/**
 * The rest of a day's money, beside the receipts on the daily collection
 * sheet: what was spent, and the cash each person took in and paid out that
 * day. (Staff loan repayments were removed with staff loans, 2026-11-07.)
 *
 * <p>Everything is what is <em>dated</em> this day. An entry made later with
 * this date appears here; nothing is guessed about when cash moved.
 *
 * <p>{@code people} is the day's cash only -- what each person should hand
 * over for this day -- not whatever is in the drawer. Amounts are strings to
 * the paisa, totalled on the server.
 *
 * @param allCampuses true when no campus was chosen; expenses with no campus
 *                    are counted only then
 */
public record DayCash(
        LocalDate date,
        boolean allCampuses,
        List<ExpenseLine> expenses,
        String expensesTotal,
        List<PersonCash> people,
        PersonCash totals
) {

    /** @param recordedBy who typed it in; null if not known */
    public record ExpenseLine(String category, String description, String method, String amount,
                              String recordedBy) {
    }

    /**
     * One person's cash for the day.
     *
     * @param name       null on the totals row, or for entries with no recorded person
     * @param feesCash   cash fee receipts, less cash reversals they did today
     * @param spentCash  cash expenses they recorded
     * @param toHandOver fees - spent
     */
    public record PersonCash(String name, String feesCash, String spentCash, String toHandOver) {
    }
}
