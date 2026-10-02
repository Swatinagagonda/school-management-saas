package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.payroll.DayBasis;
import com.schoolmanagement.payroll.SalarySlipStatus;
import com.schoolmanagement.payroll.SlipLineKind;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A salary slip and how its figures were reached. Amounts are strings, so
 * nothing on the way to the browser turns them into floating point.
 *
 * <p>Day counts are working days, except {@code offDays} (weekly offs and
 * holidays, paid) and {@code notEmployedDays} (before joining).
 *
 * @param paidDays       the days paid for: basis days less the days cut
 * @param grossPay       basic plus bonuses
 * @param totalDeduction the attendance cut plus deductions
 */
public record SalarySlipResponse(
        UUID id,
        String slipNumber,
        String period,
        SalarySlipStatus status,

        UUID staffId,
        String employeeNumber,
        String staffName,
        String designation,
        String department,
        String photoUrl,

        DayBasis dayBasis,
        int latesPerDayCut,
        int basisDays,
        int presentDays,
        int lateDays,
        int halfDays,
        int absentDays,
        int leaveDays,
        int offDays,
        int unmarkedDays,
        int notEmployedDays,
        String cutDays,
        String paidDays,

        String basicSalary,
        String attendanceCut,
        String bonusTotal,
        String deductionTotal,
        String netPay,
        String grossPay,
        String totalDeduction,
        List<Line> lines,
        List<SkippedLoan> skippedLoans,

        Instant generatedAt,
        Instant issuedAt,
        LocalDate paidOn,
        PaymentMethod paymentMethod,
        String paymentReference,
        Instant cancelledAt,
        String cancelReason,
        /** The signed-in user's own slip: someone else must change, issue or pay it. */
        boolean yours
) {

    /**
     * @param loanId       the loan a repayment line repays; null for a line added by hand
     * @param balanceAfter what is left on that loan after this month (a draft's is what it would be)
     */
    public record Line(UUID id, SlipLineKind kind, String label, String amount, UUID loanId, String balanceAfter) {
    }

    /** A loan not deducted this month. */
    public record SkippedLoan(UUID loanId, String loanNumber) {
    }
}
