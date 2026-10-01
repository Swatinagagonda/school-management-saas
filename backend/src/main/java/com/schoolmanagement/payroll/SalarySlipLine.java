package com.schoolmanagement.payroll;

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
import java.util.UUID;

/**
 * A bonus or a deduction on a salary slip, with the clerk's own label -- or,
 * when {@link #getLoan()} is set, a loan repayment added by generating the month.
 */
@Entity
@Table(name = "salary_slip_lines")
public class SalarySlipLine extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "slip_id", nullable = false, updatable = false)
    private SalarySlip slip;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10, updatable = false)
    private SlipLineKind kind;

    @Column(name = "label", nullable = false, length = 80, updatable = false)
    private String label;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    /** The loan this deduction repays; null for a line added by hand. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_id", updatable = false)
    private StaffLoan loan;

    protected SalarySlipLine() {
        // Required by JPA.
    }

    SalarySlipLine(SalarySlip slip, SlipLineKind kind, String label, BigDecimal amount, StaffLoan loan) {
        this.slip = slip;
        this.kind = kind;
        this.label = label;
        this.amount = amount;
        this.loan = loan;
    }

    public UUID getUuid() {
        return uuid;
    }

    public SlipLineKind getKind() {
        return kind;
    }

    public String getLabel() {
        return label;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public StaffLoan getLoan() {
        return loan;
    }

    public SalarySlip getSlip() {
        return slip;
    }
}
