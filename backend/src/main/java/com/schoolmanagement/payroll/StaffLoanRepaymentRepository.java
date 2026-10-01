package com.schoolmanagement.payroll;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StaffLoanRepaymentRepository extends JpaRepository<StaffLoanRepayment, Long> {

    @Query("SELECT COALESCE(SUM(r.amount), 0) FROM StaffLoanRepayment r WHERE r.loan.id = :loanId")
    BigDecimal totalFor(@Param("loanId") Long loanId);

    /** Repaid by hand in repayments recorded at or before a moment. */
    @Query("SELECT COALESCE(SUM(r.amount), 0) FROM StaffLoanRepayment r WHERE r.loan.id = :loanId "
            + "AND r.createdAt <= :at")
    BigDecimal totalRecordedBy(@Param("loanId") Long loanId, @Param("at") Instant at);

    /** Repaid by hand up to and including one repayment, in the order they were recorded. */
    @Query("SELECT COALESCE(SUM(r.amount), 0) FROM StaffLoanRepayment r WHERE r.loan.id = :loanId "
            + "AND r.id <= :repaymentId")
    BigDecimal totalThrough(@Param("loanId") Long loanId, @Param("repaymentId") Long repaymentId);

    @Query("SELECT r FROM StaffLoanRepayment r JOIN FETCH r.loan WHERE r.uuid = :uuid")
    Optional<StaffLoanRepayment> findByUuidWithLoan(@Param("uuid") UUID uuid);

    @Query("SELECT r FROM StaffLoanRepayment r WHERE r.loan.id = :loanId ORDER BY r.paidOn, r.id")
    List<StaffLoanRepayment> findForLoan(@Param("loanId") Long loanId);
}
