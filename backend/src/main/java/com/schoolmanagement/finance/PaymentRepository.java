package com.schoolmanagement.finance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment> {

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

    /**
     * {@link #sumCollectedBetween} for one person's own takings (Admin access, "Self collection", 2026-12-01): the
     * payments they received, and the reversals of those payments (whoever reversed them), so a reversed receipt
     * subtracts from the person who took it. Same status rule, and for the same reason.
     */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p LEFT JOIN p.reversalOf o "
            + "WHERE p.paymentDate BETWEEN :from AND :to "
            + "AND p.status IN (com.schoolmanagement.finance.PaymentStatus.COMPLETED, "
            + "com.schoolmanagement.finance.PaymentStatus.REVERSED) "
            + "AND ((o IS NULL AND p.receivedBy = :userId) OR (o IS NOT NULL AND o.receivedBy = :userId))")
    BigDecimal sumCollectedByBetween(@Param("userId") Long userId, @Param("from") LocalDate from,
                                     @Param("to") LocalDate to);

    /** Same status rule as {@link #sumCollectedBetween}, and for the same reason. */
    @Query("SELECT p.method, COALESCE(SUM(p.amount), 0) FROM Payment p "
            + "WHERE p.paymentDate BETWEEN :from AND :to "
            + "AND p.status IN (com.schoolmanagement.finance.PaymentStatus.COMPLETED, "
            + "com.schoolmanagement.finance.PaymentStatus.REVERSED) "
            + "GROUP BY p.method")
    List<Object[]> sumByMethodBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** {@link #sumCollectedBetween} per calendar month: year, month, amount. */
    @Query("SELECT year(p.paymentDate), month(p.paymentDate), COALESCE(SUM(p.amount), 0) FROM Payment p "
            + "WHERE p.paymentDate BETWEEN :from AND :to "
            + "AND p.status IN (com.schoolmanagement.finance.PaymentStatus.COMPLETED, "
            + "com.schoolmanagement.finance.PaymentStatus.REVERSED) "
            + "GROUP BY year(p.paymentDate), month(p.paymentDate)")
    List<Object[]> sumCollectedByMonth(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /**
     * The fee collection register (DSH-7), streamed.
     *
     * <p>Columns rather than entities, and a fetch size, for the reasons
     * {@code StudentRepository.streamForReport} sets out: this is the export
     * most likely to be run over a whole year, and a year of receipts is the
     * one result set in this system that genuinely does not fit comfortably in
     * memory.
     *
     * <p>Every status is included, reversals among them. A reversal and its
     * original both appear, and they cancel -- which is the honest rendering
     * of what happened. Filtering reversals out would leave the original
     * looking like money the school still has, and filtering both out would
     * hide a correction someone may be looking for.
     */
    @QueryHints(@QueryHint(name = "org.hibernate.fetchSize", value = "200"))
    @Query("SELECT p.receiptNumber, p.paymentDate, st.admissionNumber, "
            + "st.firstName, st.lastName, p.method, p.amount, p.status, p.referenceNumber "
            + "FROM Payment p JOIN p.student st "
            + "WHERE p.paymentDate BETWEEN :from AND :to "
            + "ORDER BY p.paymentDate, p.id")
    Stream<Object[]> streamCollectionRegister(@Param("from") LocalDate from,
                                              @Param("to") LocalDate to);
}
