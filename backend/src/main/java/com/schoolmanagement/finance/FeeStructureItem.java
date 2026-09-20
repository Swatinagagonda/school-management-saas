package com.schoolmanagement.finance;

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

/** One line of a fee structure: this head, this amount, this often. */
@Entity
@Table(name = "fee_structure_items")
public class FeeStructureItem extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fee_structure_id", nullable = false)
    private FeeStructure feeStructure;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "fee_head_id", nullable = false)
    private FeeHead feeHead;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "frequency", nullable = false, length = 20)
    private FeeFrequency frequency = FeeFrequency.MONTHLY;

    /**
     * Capped at 28 by a CHECK constraint.
     *
     * <p>Allowing 31 would mean a due date that does not exist in February,
     * and every month-end rule in the product would need a special case.
     */
    @Column(name = "due_day_of_month", nullable = false)
    private short dueDayOfMonth = 10;

    protected FeeStructureItem() {
        // Required by JPA.
    }

    public FeeStructureItem(FeeHead feeHead, BigDecimal amount, FeeFrequency frequency) {
        this.feeHead = feeHead;
        this.amount = amount;
        this.frequency = frequency;
    }

    void attachTo(FeeStructure owner) {
        this.feeStructure = owner;
    }

    public UUID getUuid() {
        return uuid;
    }

    public FeeStructure getFeeStructure() {
        return feeStructure;
    }

    public FeeHead getFeeHead() {
        return feeHead;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public FeeFrequency getFrequency() {
        return frequency;
    }

    public void setFrequency(FeeFrequency frequency) {
        this.frequency = frequency;
    }

    public short getDueDayOfMonth() {
        return dueDayOfMonth;
    }

    public void setDueDayOfMonth(short dueDayOfMonth) {
        this.dueDayOfMonth = dueDayOfMonth;
    }
}
