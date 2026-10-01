package com.schoolmanagement.payroll;

import com.schoolmanagement.platform.school.SchoolClock;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * What has been repaid on a loan, counted every time from the slips and the
 * repayments themselves -- never kept as a running total, so a cancelled slip
 * gives its instalment back with nothing to keep in step.
 *
 * <p>Salary counts as repaid once the slip is issued. A draft's deduction is
 * only set aside: it keeps another draft from deducting the same money twice.
 */
@Component
public class LoanLedger {

    /** Stands in for "no slip" in the queries that leave one slip out. */
    private static final long NO_SLIP = -1L;

    private final SalarySlipLineRepository lines;
    private final StaffLoanRepaymentRepository repayments;
    private final SchoolClock clock;

    public LoanLedger(SalarySlipLineRepository lines, StaffLoanRepaymentRepository repayments, SchoolClock clock) {
        this.lines = lines;
        this.repayments = repayments;
        this.clock = clock;
    }

    /** Repaid from issued and paid slips, and by hand. */
    public BigDecimal repaid(StaffLoan loan) {
        return lines.repaidFromSalary(loan.getId()).add(repayments.totalFor(loan.getId()));
    }

    public BigDecimal remaining(StaffLoan loan) {
        return loan.getAmount().subtract(repaid(loan));
    }

    /** What a draft slip may deduct: the amount less repayments and what every other slip has taken or set aside. */
    BigDecimal availableTo(StaffLoan loan, Long slipId) {
        return loan.getAmount()
                .subtract(repayments.totalFor(loan.getId()))
                .subtract(lines.committedOutside(loan.getId(), slipId == null ? NO_SLIP : slipId));
    }

    /** What is left to repay leaving one slip out: an issue must not take more. */
    BigDecimal leftBesides(StaffLoan loan, Long slipId) {
        return loan.getAmount()
                .subtract(repayments.totalFor(loan.getId()))
                .subtract(lines.repaidOutside(loan.getId(), slipId));
    }

    /**
     * What is left on a loan after a slip: the amount less every slip up to
     * and including that month, and every repayment by hand recorded by the
     * time the slip was issued (or by now, for a draft).
     *
     * <p>By when it was recorded, not the date paid: a slip for August that
     * is generated in October, after ₹1,000 came back by hand in September,
     * must not tell the staff member that ₹1,000 more is owed than is.
     */
    BigDecimal balanceAfter(StaffLoan loan, SalarySlip slip) {
        Instant asOf = slip.getIssuedAt() != null ? slip.getIssuedAt() : clock.now();
        return loan.getAmount()
                .subtract(repayments.totalRecordedBy(loan.getId(), asOf))
                .subtract(lines.committedUpTo(loan.getId(), slip.getPayPeriod()));
    }

    /** Closes a loan repaid in full, and reopens one a cancelled slip put money back on. */
    void refresh(StaffLoan loan) {
        BigDecimal left = remaining(loan);
        if (loan.getStatus() == StaffLoanStatus.APPROVED && left.signum() <= 0) {
            loan.close(clock.now());
        } else if (loan.getStatus() == StaffLoanStatus.CLOSED && left.signum() > 0) {
            loan.reopen();
        }
    }
}
