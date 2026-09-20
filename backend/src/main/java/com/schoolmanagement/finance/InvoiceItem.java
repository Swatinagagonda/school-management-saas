package com.schoolmanagement.finance;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * One charge on an invoice.
 *
 * <p>The description is <strong>copied</strong> from the fee head at generation
 * time rather than joined at read time. Renaming "Tuition" to "Tuition Fee"
 * next year must not retroactively change what last year's invoices say they
 * charged for -- an issued invoice is a historical document.
 */
@Entity
@Table(name = "invoice_items")
public class InvoiceItem extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    /** Nullable so deleting a head never deletes the history of charging it. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fee_head_id")
    private FeeHead feeHead;

    @Column(name = "description", nullable = false, length = 150)
    private String description;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "net_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal netAmount = BigDecimal.ZERO;

    protected InvoiceItem() {
        // Required by JPA.
    }

    public InvoiceItem(FeeHead feeHead, String description, BigDecimal amount,
                       BigDecimal discountAmount) {
        this.feeHead = feeHead;
        this.description = description;
        this.amount = amount;
        this.discountAmount = discountAmount;
        this.netAmount = amount.subtract(discountAmount);
    }

    void attachTo(Invoice owner) {
        this.invoice = owner;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public FeeHead getFeeHead() {
        return feeHead;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public BigDecimal getNetAmount() {
        return netAmount;
    }
}
