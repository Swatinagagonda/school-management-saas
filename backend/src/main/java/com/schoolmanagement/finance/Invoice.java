package com.schoolmanagement.finance;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What one student owes for one billing period.
 *
 * <p>The totals here are <em>maintained</em>, not computed on read, because a
 * defaulters report over thousands of invoices cannot re-sum allocations for
 * each one. They are kept honest by CHECK constraints -- {@code net = gross -
 * discount + fine} and {@code balance = net - paid} are verified by PostgreSQL
 * on every write, so arithmetic that drifts fails loudly instead of storing a
 * balance a parent will later dispute.
 *
 * <p>This is one of the few places in this codebase with a mapped collection.
 * It earns it: the line items have no meaning apart from their invoice, are
 * always displayed with it, and are written in the same transaction.
 */
@Entity
@Table(name = "invoices")
public class Invoice extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id")
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    @Column(name = "invoice_number", nullable = false, length = 30, updatable = false)
    private String invoiceNumber;

    @Column(name = "billing_period", nullable = false, length = 20, updatable = false)
    private String billingPeriod;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "gross_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal grossAmount = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "fine_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal fineAmount = BigDecimal.ZERO;

    @Column(name = "net_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal netAmount = BigDecimal.ZERO;

    @Column(name = "paid_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Column(name = "balance_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal balanceAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private InvoiceStatus status = InvoiceStatus.ISSUED;

    @Column(name = "voided_at")
    private Instant voidedAt;

    @Column(name = "void_reason", length = 255)
    private String voidReason;

    /** Set by an accountant; the late-fee run leaves a waived fine at zero. */
    @Column(name = "fine_waived", nullable = false)
    private boolean fineWaived;

    @Column(name = "fine_waive_reason", length = 255)
    private String fineWaiveReason;

    @Column(name = "fine_waived_by")
    private Long fineWaivedBy;

    @Column(name = "fine_waived_at")
    private Instant fineWaivedAt;

    /** The fine given up by the waiver; null for waivers made before V25 kept it. */
    @Column(name = "fine_waived_amount", precision = 12, scale = 2)
    private BigDecimal fineWaivedAmount;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    private List<InvoiceItem> items = new ArrayList<>();

    protected Invoice() {
        // Required by JPA.
    }

    public Invoice(Student student, AcademicSession session, String invoiceNumber,
                   String billingPeriod, LocalDate issueDate, LocalDate dueDate) {
        this.student = student;
        this.session = session;
        this.invoiceNumber = invoiceNumber;
        this.billingPeriod = billingPeriod;
        this.issueDate = issueDate;
        this.dueDate = dueDate;
    }

    /**
     * Adds a line and re-totals the invoice.
     *
     * <p>Totalling here rather than in the service means an invoice is never
     * momentarily inconsistent with its own lines.
     */
    public void addItem(InvoiceItem item) {
        item.attachTo(this);
        items.add(item);
        recalculateFromItems();
    }

    /** Re-derives gross, discount, net and balance from the line items. */
    public void recalculateFromItems() {
        BigDecimal gross = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;

        for (InvoiceItem item : items) {
            gross = gross.add(item.getAmount());
            discount = discount.add(item.getDiscountAmount());
        }

        this.grossAmount = gross;
        this.discountAmount = discount;
        recalculateTotals();
    }

    /**
     * Re-derives net, balance and status.
     *
     * <p>The status is <em>derived</em> (FEE-9), never set by a caller, so it
     * cannot contradict the balance. A voided invoice keeps its status, since
     * voiding is a decision rather than an arithmetic outcome.
     */
    public void recalculateTotals() {
        this.netAmount = grossAmount.subtract(discountAmount).add(fineAmount);
        this.balanceAmount = netAmount.subtract(paidAmount);

        if (status == InvoiceStatus.VOID || status == InvoiceStatus.DRAFT) {
            return;
        }

        if (balanceAmount.signum() <= 0 && netAmount.signum() > 0) {
            this.status = InvoiceStatus.PAID;
        } else if (paidAmount.signum() > 0) {
            this.status = InvoiceStatus.PARTIALLY_PAID;
        } else if (netAmount.signum() == 0) {
            // Fully waived by concessions: nothing to collect, so it is
            // settled rather than perpetually outstanding.
            this.status = InvoiceStatus.PAID;
        } else {
            this.status = InvoiceStatus.ISSUED;
        }
    }

    /**
     * Applies a payment or a reversal.
     *
     * @param delta positive for a payment, negative for a reversal
     */
    public void applyPayment(BigDecimal delta) {
        this.paidAmount = paidAmount.add(delta);
        recalculateTotals();
    }

    /** Marks this invoice overdue if it is past due and still owes money. */
    public boolean markOverdueIfPast(LocalDate today) {
        if (status == InvoiceStatus.ISSUED && dueDate.isBefore(today)
                && balanceAmount.signum() > 0) {
            this.status = InvoiceStatus.OVERDUE;
            return true;
        }
        return false;
    }

    /**
     * Sets the late fee this invoice carries, as the late-fee run computed it.
     *
     * <p>Never below what has already been paid towards the fine: lowering it
     * further would leave the invoice owing a negative balance, which the
     * CHECK constraint refuses. Returns whether anything changed.
     */
    public boolean applyFine(BigDecimal fine) {
        BigDecimal floor = paidAmount.subtract(grossAmount.subtract(discountAmount)).max(BigDecimal.ZERO);
        BigDecimal target = fineWaived ? BigDecimal.ZERO : fine.max(floor);
        if (target.compareTo(fineAmount) == 0) {
            return false;
        }
        this.fineAmount = target;
        retotalKeepingOverdue();
        return true;
    }

    /** Clears the fine for good; the reason is kept for the audit trail. */
    public void waiveFine(String reason, Long userId) {
        this.fineWaived = true;
        this.fineWaiveReason = reason;
        this.fineWaivedBy = userId;
        this.fineWaivedAt = Instant.now();
        this.fineWaivedAmount = fineAmount;
        this.fineAmount = BigDecimal.ZERO;
        retotalKeepingOverdue();
    }

    /** A fine changes the amounts, not the fact that the invoice is late. */
    private void retotalKeepingOverdue() {
        boolean wasOverdue = status == InvoiceStatus.OVERDUE;
        recalculateTotals();
        if (wasOverdue && status == InvoiceStatus.ISSUED) {
            this.status = InvoiceStatus.OVERDUE;
        }
    }

    public void voidInvoice(String reason) {
        this.status = InvoiceStatus.VOID;
        this.voidedAt = Instant.now();
        this.voidReason = reason;
    }

    public boolean isVoided() {
        return status == InvoiceStatus.VOID;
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

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }

    public void setSchoolClass(SchoolClass schoolClass) {
        this.schoolClass = schoolClass;
    }

    public Campus getCampus() {
        return campus;
    }

    public void setCampus(Campus campus) {
        this.campus = campus;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public String getBillingPeriod() {
        return billingPeriod;
    }

    public LocalDate getIssueDate() {
        return issueDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public BigDecimal getGrossAmount() {
        return grossAmount;
    }

    public BigDecimal getDiscountAmount() {
        return discountAmount;
    }

    public BigDecimal getFineAmount() {
        return fineAmount;
    }

    public void setFineAmount(BigDecimal fineAmount) {
        this.fineAmount = fineAmount;
        recalculateTotals();
    }

    public BigDecimal getNetAmount() {
        return netAmount;
    }

    public BigDecimal getPaidAmount() {
        return paidAmount;
    }

    public BigDecimal getBalanceAmount() {
        return balanceAmount;
    }

    public InvoiceStatus getStatus() {
        return status;
    }

    public Instant getVoidedAt() {
        return voidedAt;
    }

    public String getVoidReason() {
        return voidReason;
    }

    public boolean isFineWaived() {
        return fineWaived;
    }

    public String getFineWaiveReason() {
        return fineWaiveReason;
    }

    public BigDecimal getFineWaivedAmount() {
        return fineWaivedAmount;
    }

    public List<InvoiceItem> getItems() {
        return items;
    }
}
