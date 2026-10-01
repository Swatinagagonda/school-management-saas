package com.schoolmanagement.payroll;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface SalarySlipLineRepository extends JpaRepository<SalarySlipLine, Long> {

    /** Repaid from salary: deductions on slips that are issued or paid. */
    @Query("SELECT COALESCE(SUM(l.amount), 0) FROM SalarySlipLine l WHERE l.loan.id = :loanId "
            + "AND l.slip.status IN (com.schoolmanagement.payroll.SalarySlipStatus.ISSUED, "
            + "com.schoolmanagement.payroll.SalarySlipStatus.PAID)")
    BigDecimal repaidFromSalary(@Param("loanId") Long loanId);

    /** Repaid, or set to be repaid on a draft, by every slip but one (0 for none). */
    @Query("SELECT COALESCE(SUM(l.amount), 0) FROM SalarySlipLine l WHERE l.loan.id = :loanId "
            + "AND l.slip.status <> com.schoolmanagement.payroll.SalarySlipStatus.CANCELLED "
            + "AND l.slip.id <> :slipId")
    BigDecimal committedOutside(@Param("loanId") Long loanId, @Param("slipId") Long slipId);

    /** Issued and paid slips only, other than one: what an issue must not overshoot. */
    @Query("SELECT COALESCE(SUM(l.amount), 0) FROM SalarySlipLine l WHERE l.loan.id = :loanId "
            + "AND l.slip.status IN (com.schoolmanagement.payroll.SalarySlipStatus.ISSUED, "
            + "com.schoolmanagement.payroll.SalarySlipStatus.PAID) AND l.slip.id <> :slipId")
    BigDecimal repaidOutside(@Param("loanId") Long loanId, @Param("slipId") Long slipId);

    /** Repaid from salary by slips issued at or before a moment, and not cancelled since. */
    @Query("SELECT COALESCE(SUM(l.amount), 0) FROM SalarySlipLine l WHERE l.loan.id = :loanId "
            + "AND l.slip.status IN (com.schoolmanagement.payroll.SalarySlipStatus.ISSUED, "
            + "com.schoolmanagement.payroll.SalarySlipStatus.PAID) AND l.slip.issuedAt <= :at")
    BigDecimal repaidFromSalaryBy(@Param("loanId") Long loanId, @Param("at") Instant at);

    /** Taken or set aside by slips (not cancelled) up to and including a month. */
    @Query("SELECT COALESCE(SUM(l.amount), 0) FROM SalarySlipLine l WHERE l.loan.id = :loanId "
            + "AND l.slip.status <> com.schoolmanagement.payroll.SalarySlipStatus.CANCELLED "
            + "AND l.slip.payPeriod <= :period")
    BigDecimal committedUpTo(@Param("loanId") Long loanId, @Param("period") String period);

    /** A loan's deductions on slips that are not cancelled, in month order. */
    @Query("SELECT l FROM SalarySlipLine l JOIN FETCH l.slip s WHERE l.loan.id = :loanId "
            + "AND s.status <> com.schoolmanagement.payroll.SalarySlipStatus.CANCELLED "
            + "ORDER BY s.payPeriod, l.id")
    List<SalarySlipLine> findForLoan(@Param("loanId") Long loanId);
}
