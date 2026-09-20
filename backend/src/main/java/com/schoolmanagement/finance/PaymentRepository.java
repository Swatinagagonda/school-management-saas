package com.schoolmanagement.finance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByUuid(UUID uuid);

    @Query("SELECT p FROM Payment p LEFT JOIN FETCH p.allocations WHERE p.uuid = :uuid")
    Optional<Payment> findByUuidWithAllocations(@Param("uuid") UUID uuid);

    @Query("SELECT p FROM Payment p WHERE p.student.id = :studentId "
            + "ORDER BY p.paymentDate DESC, p.id DESC")
    List<Payment> findForStudent(@Param("studentId") Long studentId);

    @EntityGraph(attributePaths = "student")
    Page<Payment> findAllByOrderByPaymentDateDescIdDesc(Pageable pageable);

    /** Whether this payment has already been reversed (FEE-12). */
    boolean existsByReversalOfId(Long paymentId);

    /**
     * Net collections in a range.
     *
     * <p>A SUM over the signed amount, so a reversal subtracts itself and no
     * report has to special-case it.
     *
     * <p><strong>REVERSED is included deliberately.</strong> Filtering it out
     * would drop the original +5,000 while keeping its -5,000 twin, reporting
     * a net loss on a payment that was simply undone. Both halves must be in
     * the sum for them to cancel.
     *
     * <p>It also keeps cash accounting honest across periods: money taken in
     * April and refunded in June shows +5,000 in April and -5,000 in June,
     * which is what actually happened, rather than retroactively erasing
     * April.
     *
     * <p>PENDING and FAILED stay out: an uncleared cheque is not collected
     * money.
     */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p "
            + "WHERE p.paymentDate BETWEEN :from AND :to "
            + "AND p.status IN (com.schoolmanagement.finance.PaymentStatus.COMPLETED, "
            + "com.schoolmanagement.finance.PaymentStatus.REVERSED)")
    BigDecimal sumCollectedBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Same status rule as {@link #sumCollectedBetween}, and for the same reason. */
    @Query("SELECT p.method, COALESCE(SUM(p.amount), 0) FROM Payment p "
            + "WHERE p.paymentDate BETWEEN :from AND :to "
            + "AND p.status IN (com.schoolmanagement.finance.PaymentStatus.COMPLETED, "
            + "com.schoolmanagement.finance.PaymentStatus.REVERSED) "
            + "GROUP BY p.method")
    List<Object[]> sumByMethodBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
