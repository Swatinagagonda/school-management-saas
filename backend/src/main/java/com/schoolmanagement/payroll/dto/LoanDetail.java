package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.payroll.SalarySlipStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A loan with every repayment, oldest first, and the months skipped.
 *
 * <p>A deduction on a draft slip is listed with {@code slipStatus} DRAFT: it
 * is what the month will repay once issued, and its balance is what it would be.
 */
public record LoanDetail(LoanResponse loan, List<Entry> history, List<String> skippedPeriods) {

    /**
     * @param source SALARY or CASH
     * @param period the slip's month, for a salary deduction
     * @param date        the month's last day for a deduction; the day paid for a repayment by hand
     * @param repaymentId a repayment by hand, whose receipt can be printed
     */
    public record Entry(
            String source,
            String period,
            LocalDate date,
            UUID slipId,
            String slipNumber,
            SalarySlipStatus slipStatus,
            String reference,
            UUID repaymentId,
            String receiptNumber,
            String amount,
            String balanceAfter
    ) {
    }
}
