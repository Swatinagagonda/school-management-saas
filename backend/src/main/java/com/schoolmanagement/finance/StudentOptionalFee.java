package com.schoolmanagement.finance;

import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/**
 * One student taking one optional fee for a school year (owner, 2026-12-07; V78): transport, a trip, a club.
 * Only students with this are billed the optional item, at the amount and as often as their class fee list says.
 */
@Entity
@Table(name = "student_optional_fees")
public class StudentOptionalFee extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "fee_head_id", nullable = false, updatable = false)
    private FeeHead feeHead;

    protected StudentOptionalFee() {
        // Required by JPA.
    }

    public StudentOptionalFee(Student student, AcademicSession session, FeeHead feeHead) {
        this.student = student;
        this.session = session;
        this.feeHead = feeHead;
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
}
