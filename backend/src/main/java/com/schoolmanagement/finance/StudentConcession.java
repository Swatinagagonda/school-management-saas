package com.schoolmanagement.finance;

import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A discount for one student (FEE-3).
 *
 * <p>A null fee head means the concession applies to every head: sibling and
 * staff discounts usually work that way, scholarships often target tuition
 * alone.
 *
 * <p>The reason is NOT NULL by design. An unexplained discount on a fee ledger
 * is how fee fraud happens; requiring one makes the ledger auditable.
 */
@Entity
@Table(name = "student_concessions")
public class StudentConcession extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    /** Null means every fee head. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "fee_head_id")
    private FeeHead feeHead;

    @Enumerated(EnumType.STRING)
    @Column(name = "concession_type", nullable = false, length = 20)
    private ConcessionType concessionType;

    @Column(name = "value", nullable = false, precision = 12, scale = 2)
    private BigDecimal value;

    @Column(name = "reason", nullable = false, length = 255)
    private String reason;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;

    @Column(name = "valid_to")
    private LocalDate validTo;

    /** While this concession is active, no late fee is charged to the student. */
    @Column(name = "exempt_late_fee", nullable = false)
    private boolean exemptLateFee;

    protected StudentConcession() {
        // Required by JPA.
    }

    public StudentConcession(Student student, AcademicSession session,
                             ConcessionType concessionType, BigDecimal value,
                             String reason, LocalDate validFrom) {
        this.student = student;
        this.session = session;
        this.concessionType = concessionType;
        this.value = value;
        this.reason = reason;
        this.validFrom = validFrom;
    }

    /** Whether this concession is in force on a date. */
    public boolean isActiveOn(LocalDate date) {
        if (date.isBefore(validFrom)) {
            return false;
        }
        return validTo == null || !date.isAfter(validTo);
    }

    /** Whether it applies to a particular head; a null head matches everything. */
    public boolean appliesTo(FeeHead head) {
        return feeHead == null || (head != null && feeHead.getId().equals(head.getId()));
    }

    public BigDecimal discountOn(BigDecimal amount) {
        return concessionType.discountOn(amount, value);
    }

    public UUID getUuid() {
        return uuid;
    }

    public Student getStudent() {
        return student;
    }

    public AcademicSession getSession() {
        return session;
    }

    public FeeHead getFeeHead() {
        return feeHead;
    }

    public void setFeeHead(FeeHead feeHead) {
        this.feeHead = feeHead;
    }

    public ConcessionType getConcessionType() {
        return concessionType;
    }

    public BigDecimal getValue() {
        return value;
    }

    public String getReason() {
        return reason;
    }

    public Long getApprovedBy() {
        return approvedBy;
    }

    public void setApprovedBy(Long approvedBy) {
        this.approvedBy = approvedBy;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public LocalDate getValidTo() {
        return validTo;
    }

    public void setValidTo(LocalDate validTo) {
        this.validTo = validTo;
    }

    public boolean isExemptLateFee() {
        return exemptLateFee;
    }

    public void setExemptLateFee(boolean exemptLateFee) {
        this.exemptLateFee = exemptLateFee;
    }
}
