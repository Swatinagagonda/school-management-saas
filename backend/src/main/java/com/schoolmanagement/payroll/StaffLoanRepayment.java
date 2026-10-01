package com.schoolmanagement.payroll;

import com.schoolmanagement.finance.PaymentMethod;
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

/** Money paid back on a loan by hand, outside salary: settling early. It gets a printed receipt. */
@Entity
@Table(name = "staff_loan_repayments")
public class StaffLoanRepayment extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "loan_id", nullable = false, updatable = false)
    private StaffLoan loan;

    /** "LR-2026-000001", from the school's own counter, like a fee receipt. */
    @Column(name = "receipt_number", nullable = false, length = 30, updatable = false)
    private String receiptNumber;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "paid_on", nullable = false, updatable = false)
    private LocalDate paidOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20, updatable = false)
    private PaymentMethod paymentMethod;

    @Column(name = "reference", length = 80, updatable = false)
    private String reference;

    @Column(name = "recorded_by", updatable = false)
    private Long recordedBy;

    protected StaffLoanRepayment() {
        // Required by JPA.
    }

    public StaffLoanRepayment(StaffLoan loan, String receiptNumber, BigDecimal amount, LocalDate paidOn,
                              PaymentMethod method, String reference, Long recordedBy) {
        this.loan = loan;
        this.receiptNumber = receiptNumber;
        this.amount = amount;
        this.paidOn = paidOn;
        this.paymentMethod = method;
        this.reference = reference;
        this.recordedBy = recordedBy;
    }

    public UUID getUuid() {
        return uuid;
    }

    public StaffLoan getLoan() {
        return loan;
    }

    public String getReceiptNumber() {
        return receiptNumber;
    }

    public Long getRecordedBy() {
        return recordedBy;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public String getReference() {
        return reference;
    }
}
