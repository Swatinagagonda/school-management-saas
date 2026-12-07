package com.schoolmanagement.finance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, Long>, JpaSpecificationExecutor<Invoice> {

    Optional<Invoice> findByUuid(UUID uuid);

    /**
     * Locks every invoice of the student, in id order, until the transaction
     * ends: taken before a payment reads any balance, so a payment arriving at
     * the same moment (the counter and the parent online) waits, then reads
     * what the first left. Always the student's whole set and always in id
     * order, so two payers cannot each hold an invoice the other needs.
     */
    @Query(value = "SELECT id FROM invoices WHERE student_id = :studentId ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Long> lockForPayment(@Param("studentId") Long studentId);

    /** {@link #lockForPayment}, for the student whose invoice this is. */
    @Query(value = "SELECT id FROM invoices WHERE student_id = "
            + "(SELECT student_id FROM invoices WHERE id = :invoiceId) ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Long> lockForPaymentOn(@Param("invoiceId") Long invoiceId);

    @Query("SELECT i FROM Invoice i LEFT JOIN FETCH i.items WHERE i.uuid = :uuid")
    Optional<Invoice> findByUuidWithItems(@Param("uuid") UUID uuid);

    Optional<Invoice> findByInvoiceNumber(String invoiceNumber);

    /**
     * Which students already have an invoice for a period.
     *
     * <p>FEE-5's fast path. Generation loads this set once and skips those
     * students, so a re-run does almost no work instead of attempting hundreds
     * of inserts and catching hundreds of constraint violations. The unique
     * constraint is still the guarantee; this is the efficient path to it.
     */
    @Query("SELECT i.student.id FROM Invoice i "
            + "WHERE i.session.id = :sessionId AND i.billingPeriod = :period")
    List<Long> findStudentIdsInvoicedFor(@Param("sessionId") Long sessionId,
                                         @Param("period") String period);

    /** Whether any fee bills exist for a month: the Fee collection warning. */
    boolean existsBySessionIdAndBillingPeriod(Long sessionId, String billingPeriod);

    /** Discounts on a school year's fee bills so far, cancelled bills left out (owner, 2026-12-07). */
    @Query("SELECT COALESCE(SUM(i.discountAmount), 0) FROM Invoice i "
            + "WHERE i.session.id = :sessionId AND i.status <> com.schoolmanagement.finance.InvoiceStatus.VOID")
    java.math.BigDecimal sumDiscountForSession(@Param("sessionId") Long sessionId);

    @EntityGraph(attributePaths = "student")
    Page<Invoice> findAllByOrderByIssueDateDescIdDesc(Pageable pageable);

    @Query("SELECT i FROM Invoice i WHERE i.student.id = :studentId "
            + "ORDER BY i.issueDate DESC, i.id DESC")
    List<Invoice> findForStudent(@Param("studentId") Long studentId);

    /** Outstanding invoices for a student, oldest due first: the allocation order. */
    @Query("SELECT i FROM Invoice i WHERE i.student.id = :studentId "
            + "AND i.status IN (com.schoolmanagement.finance.InvoiceStatus.ISSUED, "
            + "com.schoolmanagement.finance.InvoiceStatus.PARTIALLY_PAID, "
            + "com.schoolmanagement.finance.InvoiceStatus.OVERDUE) "
            + "AND i.balanceAmount > 0 "
            + "ORDER BY i.dueDate ASC, i.id ASC")
    List<Invoice> findOutstandingForStudent(@Param("studentId") Long studentId);

    /**
     * Fee reminders (STEP 2G-a): every invoice still owing, due on or before
     * {@code dueBy}, with its student. Paid, void and draft invoices never.
     */
    @Query("SELECT i FROM Invoice i JOIN FETCH i.student "
            + "WHERE i.status IN (com.schoolmanagement.finance.InvoiceStatus.ISSUED, "
            + "com.schoolmanagement.finance.InvoiceStatus.PARTIALLY_PAID, "
            + "com.schoolmanagement.finance.InvoiceStatus.OVERDUE) "
            + "AND i.dueDate <= :dueBy AND i.balanceAmount > 0 "
            + "ORDER BY i.dueDate ASC, i.id ASC")
    List<Invoice> findOpenDueBy(@Param("dueBy") LocalDate dueBy);

    /** Defaulters (FEE-14): unpaid and past due. */
    @Query("SELECT i FROM Invoice i JOIN FETCH i.student "
            + "WHERE i.status IN (com.schoolmanagement.finance.InvoiceStatus.ISSUED, "
            + "com.schoolmanagement.finance.InvoiceStatus.PARTIALLY_PAID, "
            + "com.schoolmanagement.finance.InvoiceStatus.OVERDUE) "
            + "AND i.dueDate < :asOf AND i.balanceAmount > 0 "
            + "ORDER BY i.dueDate ASC")
    List<Invoice> findOverdueAsOf(@Param("asOf") LocalDate asOf);

    @Query("SELECT COALESCE(SUM(i.netAmount), 0) FROM Invoice i "
            + "WHERE i.status <> com.schoolmanagement.finance.InvoiceStatus.VOID "
            + "AND i.issueDate BETWEEN :from AND :to")
    BigDecimal sumBilledBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("SELECT COALESCE(SUM(i.balanceAmount), 0) FROM Invoice i "
            + "WHERE i.status IN (com.schoolmanagement.finance.InvoiceStatus.ISSUED, "
            + "com.schoolmanagement.finance.InvoiceStatus.PARTIALLY_PAID, "
            + "com.schoolmanagement.finance.InvoiceStatus.OVERDUE)")
    BigDecimal sumOutstanding();

    /** How many invoices make up {@link #sumOutstanding}: the dashboard's dues count. */
    @Query("SELECT COUNT(i) FROM Invoice i WHERE i.status IN (com.schoolmanagement.finance.InvoiceStatus.ISSUED, "
            + "com.schoolmanagement.finance.InvoiceStatus.PARTIALLY_PAID, "
            + "com.schoolmanagement.finance.InvoiceStatus.OVERDUE) "
            + "AND i.balanceAmount > 0")
    long countOutstanding();

    /**
     * Billed and still unpaid per billing month (yyyy-MM), for the dashboard's
     * paid-against-unpaid chart. Grouped by the month the fee is for, not the
     * day it was issued, so a month's fees stay together however late they
     * were generated. Void invoices count for nothing.
     */
    @Query("SELECT i.billingPeriod, COALESCE(SUM(i.netAmount), 0), COALESCE(SUM(i.balanceAmount), 0) "
            + "FROM Invoice i WHERE i.status <> com.schoolmanagement.finance.InvoiceStatus.VOID "
            + "AND i.billingPeriod IN :periods GROUP BY i.billingPeriod")
    List<Object[]> billedByPeriod(@Param("periods") java.util.Collection<String> periods);

    /**
     * One billing month's fees per section, by each student's enrolment in the
     * session (the same "in Class 5 A" as {@code ClassScope}). Students not in
     * a section this session are not in any row.
     */
    @Query("SELECT e.section.id, COALESCE(SUM(i.netAmount), 0), COALESCE(SUM(i.balanceAmount), 0) "
            + "FROM Invoice i JOIN Enrollment e ON e.student = i.student "
            + "WHERE e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED "
            + "AND i.status <> com.schoolmanagement.finance.InvoiceStatus.VOID "
            + "AND i.billingPeriod = :period GROUP BY e.section.id")
    List<Object[]> billedBySection(@Param("sessionId") Long sessionId, @Param("period") String period);

    /**
     * Unpaid invoices already carrying a fine, whatever their due date: the
     * late-fee run re-checks these too, so a fine never outlives the rule
     * that produced it.
     */
    @Query("SELECT i FROM Invoice i JOIN FETCH i.student "
            + "WHERE i.status IN (com.schoolmanagement.finance.InvoiceStatus.ISSUED, "
            + "com.schoolmanagement.finance.InvoiceStatus.PARTIALLY_PAID, "
            + "com.schoolmanagement.finance.InvoiceStatus.OVERDUE) "
            + "AND i.balanceAmount > 0 AND i.fineAmount > 0")
    List<Invoice> findUnpaidWithFine();

    /**
     * Paid invoices and the day each was fully paid: the latest completed
     * payment towards it. Reversed payments do not count, and an invoice that
     * a reversal reopened is not PAID, so it is not here.
     */
    @Query("SELECT i.id, MAX(p.paymentDate) FROM PaymentAllocation a JOIN a.invoice i JOIN a.payment p "
            + "WHERE i.status = com.schoolmanagement.finance.InvoiceStatus.PAID "
            + "AND p.status = com.schoolmanagement.finance.PaymentStatus.COMPLETED "
            + "GROUP BY i.id HAVING MAX(p.paymentDate) BETWEEN :from AND :to")
    List<Object[]> findPaidBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Invoices with their student and class, for a report. */
    @EntityGraph(attributePaths = {"student", "schoolClass"})
    List<Invoice> findAllByIdIn(java.util.Collection<Long> ids);

    /** The discounts report: a concession or a waived late fee, issued in a range. */
    @Query("SELECT i FROM Invoice i JOIN FETCH i.student LEFT JOIN FETCH i.schoolClass "
            + "WHERE i.status <> com.schoolmanagement.finance.InvoiceStatus.VOID "
            + "AND (i.discountAmount > 0 OR i.fineWaived = true) "
            + "AND i.issueDate BETWEEN :from AND :to ORDER BY i.issueDate, i.invoiceNumber")
    List<Invoice> findDiscountedBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Invoices with their lines, for printing a batch of vouchers in two queries. */
    @Query("SELECT DISTINCT i FROM Invoice i LEFT JOIN FETCH i.items WHERE i.id IN :ids")
    List<Invoice> findWithItemsByIdIn(@Param("ids") java.util.Collection<Long> ids);
}
