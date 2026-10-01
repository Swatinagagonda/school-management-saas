package com.schoolmanagement.payroll;

import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.people.staff.Staff;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An interest-free advance to a staff member, repaid from salary.
 *
 * <p>What has been repaid is not kept here: {@link LoanLedger} counts it from
 * issued and paid slips and from repayments by hand, so there is no running
 * total to drift. The service checks what may change when.
 */
@Entity
@Table(name = "staff_loans")
public class StaffLoan extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "staff_id", nullable = false, updatable = false)
    private Staff staff;

    @Column(name = "loan_number", nullable = false, length = 30, updatable = false)
    private String loanNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private StaffLoanStatus status = StaffLoanStatus.REQUESTED;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "instalment", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal instalment;

    @Column(name = "start_period", nullable = false, length = 7, updatable = false)
    private String startPeriod;

    @Column(name = "reason", nullable = false, length = 255, updatable = false)
    private String reason;

    @Column(name = "requested_by", updatable = false)
    private Long requestedBy;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "disbursed_on")
    private LocalDate disbursedOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "disbursement_method", length = 20)
    private PaymentMethod disbursementMethod;

    @Column(name = "disbursement_reference", length = 80)
    private String disbursementReference;

    @Column(name = "expense_id")
    private Long expenseId;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "decision_note", length = 255)
    private String decisionNote;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected StaffLoan() {
        // Required by JPA.
    }

    public StaffLoan(Staff staff, String loanNumber, BigDecimal amount, BigDecimal instalment,
                     String startPeriod, String reason, Long requestedBy) {
        this.staff = staff;
        this.loanNumber = loanNumber;
        this.amount = amount;
        this.instalment = instalment;
        this.startPeriod = startPeriod;
        this.reason = reason;
        this.requestedBy = requestedBy;
    }

    void approve(Long by, Instant at, LocalDate on, PaymentMethod method, String reference, Long expense) {
        this.status = StaffLoanStatus.APPROVED;
        this.approvedBy = by;
        this.approvedAt = at;
        this.disbursedOn = on;
        this.disbursementMethod = method;
        this.disbursementReference = reference;
        this.expenseId = expense;
    }

    void decline(StaffLoanStatus outcome, String note, Long by) {
        this.status = outcome;
        this.decisionNote = note;
        this.decidedBy = by;
    }

    void close(Instant at) {
        this.status = StaffLoanStatus.CLOSED;
        this.closedAt = at;
    }

    void reopen() {
        this.status = StaffLoanStatus.APPROVED;
        this.closedAt = null;
    }

    /** Whether salary is deducted for it in a month. */
    boolean deductsIn(String period) {
        return status == StaffLoanStatus.APPROVED && startPeriod.compareTo(period) <= 0;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Staff getStaff() {
        return staff;
    }

    public String getLoanNumber() {
        return loanNumber;
    }

    public StaffLoanStatus getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getInstalment() {
        return instalment;
    }

    public String getStartPeriod() {
        return startPeriod;
    }

    public String getReason() {
        return reason;
    }

    public Long getRequestedBy() {
        return requestedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public LocalDate getDisbursedOn() {
        return disbursedOn;
    }

    public PaymentMethod getDisbursementMethod() {
        return disbursementMethod;
    }

    public String getDisbursementReference() {
        return disbursementReference;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public Instant getClosedAt() {
        return closedAt;
    }
}
