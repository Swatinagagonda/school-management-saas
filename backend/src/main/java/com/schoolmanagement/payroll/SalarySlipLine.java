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
 * A bonus or a deduction on a salary slip, with the clerk's own label. (Staff loans and their repayment
 * lines were removed on 2026-11-07.)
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

    protected SalarySlipLine() {
        // Required by JPA.
    }

    SalarySlipLine(SalarySlip slip, SlipLineKind kind, String label, BigDecimal amount) {
        this.slip = slip;
        this.kind = kind;
        this.label = label;
        this.amount = amount;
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

    public SalarySlip getSlip() {
        return slip;
    }
}
