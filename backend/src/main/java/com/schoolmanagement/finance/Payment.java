package com.schoolmanagement.finance;

import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Money received from a family (FEE-8, FEE-10).
 *
 * <p>The amount is <strong>signed</strong>: a reversal carries the negative of
 * what it undoes. That means {@code SUM(amount)} over a student is their true
 * net payment without special-casing statuses in every report, and a CHECK
 * constraint enforces the sign against {@code reversal_of_id} so the two can
 * never disagree.
 *
 * <p>Nothing here is ever edited away. A reversal (FEE-12) is a new row
 * pointing at the original, because "why is this receipt different from the
 * printed one the parent is holding?" must always have an answer.
 */
@Entity
@Table(name = "payments")
public class Payment extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(name = "receipt_number", nullable = false, length = 30, updatable = false)
    private String receiptNumber;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20)
    private PaymentMethod method;

    @Column(name = "reference_number", length = 80)
    private String referenceNumber;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Column(name = "received_by")
    private Long receivedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentStatus status = PaymentStatus.COMPLETED;

    /** Set only on a reversal, pointing at the payment it undoes. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reversal_of_id", updatable = false)
    private Payment reversalOf;

    @Column(name = "notes", length = 500)
    private String notes;

    /** Who brought the money to the counter (owner, 2026-12-26, V94); null when not recorded. */
    @Column(name = "received_from", length = 120)
    private String receivedFrom;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    private List<PaymentAllocation> allocations = new ArrayList<>();

    protected Payment() {
        // Required by JPA.
    }

    public Payment(Student student, String receiptNumber, BigDecimal amount,
                   PaymentMethod method, LocalDate paymentDate) {
        this.student = student;
        this.receiptNumber = receiptNumber;
        this.amount = amount;
        this.method = method;
        this.paymentDate = paymentDate;
    }

    /**
     * Builds the compensating entry that undoes this payment (FEE-12), dated
     * {@code on} -- the school's today, so it lands on the right cash sheet.
     */
    public Payment createReversal(String newReceiptNumber, String reason, Long userId, LocalDate on) {
        Payment reversal = new Payment(student, newReceiptNumber, amount.negate(),
                method, on);
        reversal.reversalOf = this;
        reversal.status = PaymentStatus.COMPLETED;
        reversal.notes = reason;
        reversal.receivedBy = userId;
        return reversal;
    }

    public void addAllocation(PaymentAllocation allocation) {
        allocation.attachTo(this);
        allocations.add(allocation);
    }

    public boolean isReversal() {
        return reversalOf != null;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Student getStudent() {
        return student;
    }

    public String getReceiptNumber() {
        return receiptNumber;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public String getReferenceNumber() {
        return referenceNumber;
    }

    public void setReferenceNumber(String referenceNumber) {
        this.referenceNumber = referenceNumber;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public Long getReceivedBy() {
        return receivedBy;
    }

    public void setReceivedBy(Long receivedBy) {
        this.receivedBy = receivedBy;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public void setStatus(PaymentStatus status) {
        this.status = status;
    }

    public Payment getReversalOf() {
        return reversalOf;
    }

    public String getNotes() {
        return notes;
    }

    public String getReceivedFrom() {
        return receivedFrom;
    }

    public void setReceivedFrom(String receivedFrom) {
        this.receivedFrom = receivedFrom;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public List<PaymentAllocation> getAllocations() {
        return allocations;
    }
}
