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
 * How much of a payment went to which invoice (FEE-9).
 *
 * <p>This table is why a payment is not simply "for an invoice". A family pays
 * one amount against three outstanding bills; the counter clerk should not
 * have to split it into three transactions, and the ledger should still show
 * exactly what each invoice received.
 */
@Entity
@Table(name = "payment_allocations")
public class PaymentAllocation extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    /** Signed to match its payment, so a reversal's allocations subtract. */
    @Column(name = "allocated_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal allocatedAmount;

    protected PaymentAllocation() {
        // Required by JPA.
    }

    public PaymentAllocation(Invoice invoice, BigDecimal allocatedAmount) {
        this.invoice = invoice;
        this.allocatedAmount = allocatedAmount;
    }

    void attachTo(Payment owner) {
        this.payment = owner;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Payment getPayment() {
        return payment;
    }

    public Invoice getInvoice() {
        return invoice;
    }

    public BigDecimal getAllocatedAmount() {
        return allocatedAmount;
    }
}
