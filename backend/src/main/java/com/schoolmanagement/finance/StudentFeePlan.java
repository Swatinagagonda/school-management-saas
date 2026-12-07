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
import java.util.UUID;

/** One student's payment plan for a school year (owner, 2026-12-07; V79). No row: the school's default plan. */
@Entity
@Table(name = "student_fee_plans")
public class StudentFeePlan extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan", nullable = false, length = 20)
    private FeePlan plan;

    protected StudentFeePlan() {
        // Required by JPA.
    }

    public StudentFeePlan(Student student, AcademicSession session, FeePlan plan) {
        this.student = student;
        this.session = session;
        this.plan = plan;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Student getStudent() {
        return student;
    }

    public FeePlan getPlan() {
        return plan;
    }

    public void setPlan(FeePlan plan) {
        this.plan = plan;
    }
}
