package com.schoolmanagement.payroll.dto;

import java.util.List;

/**
 * Every slip for a month, with totals. Cancelled slips are listed but left
 * out of the totals.
 *
 * @param monthOver   false while the month is still running: days still to come count as unmarked
 * @param eligible    staff on the payroll this month (active or on leave, joined by the month's end)
 */
public record SalaryMonth(
        String period,
        boolean monthOver,
        int eligible,
        Totals totals,
        List<SalarySlipResponse> slips
) {

    public record Totals(int slips, int drafts, int issued, int paid,
                         String netTotal, String paidTotal, String unpaidTotal) {
    }
}
