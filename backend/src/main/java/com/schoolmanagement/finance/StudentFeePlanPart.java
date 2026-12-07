package com.schoolmanagement.finance;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** One part of a family's own plan (owner, 2026-12-07; V79): how much, due when. */
@Entity
@Table(name = "student_fee_plan_parts")
public class StudentFeePlanPart extends TenantAware {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false, updatable = false)
    private StudentFeePlan plan;

    @Column(name = "part_no", nullable = false)
    private short partNo;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    protected StudentFeePlanPart() {
        // Required by JPA.
    }

    public StudentFeePlanPart(StudentFeePlan plan, int partNo, BigDecimal amount, LocalDate dueDate) {
        this.plan = plan;
        this.partNo = (short) partNo;
        this.amount = amount;
        this.dueDate = dueDate;
    }

    public int getPartNo() {
        return partNo;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }
}
