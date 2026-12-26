package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.FeePlan;

import java.time.LocalDate;

/**
 * The family's fee picture at the counter (owner, 2026-12-26): what the accountant reads out before taking money.
 *
 * @param yearly            the class fees are yearly amounts, paid by a plan
 * @param plan              the family's own plan; null when they use the school default
 * @param defaultPlan       the school's default plan, shown when {@code plan} is null
 * @param yearToPay         this school year's fees for the student (months left, after discounts); null unless yearly
 * @param billedThisYear    the total of this school year's fee bills so far
 * @param paidThisYear      paid so far on this school year's fee bills
 * @param remainingThisYear yearToPay less paidThisYear, never below zero; null unless yearly
 * @param dueNow            owed on fee bills already made
 * @param nextDueDate       the oldest unpaid bill's due date; null when nothing is owed
 * @param sessionName       the school year these totals are for, "2026-2027" (owner, 2026-12-26: not "this year",
 *                          which reads as the calendar year when a family pays January's fee in December)
 */
public record StudentFeeSummary(
        boolean yearly,
        FeePlan plan,
        FeePlan defaultPlan,
        String yearToPay,
        String billedThisYear,
        String paidThisYear,
        String remainingThisYear,
        String dueNow,
        LocalDate nextDueDate,
        String sessionName,
        /** The last month of the current term, "2026-10", before Term 2 falls due; null when not set or past. */
        String termEnd,
        /** The school year's last month, "2027-03". */
        String yearEnd
) {
}
