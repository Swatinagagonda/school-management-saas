package com.schoolmanagement.payroll;

import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.people.staff.Staff;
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
 * One staff member's pay for one month.
 *
 * <p>The attendance counts and the arithmetic are copied onto the slip, so a
 * slip printed next year shows what was paid, even after the register or the
 * basic salary has changed. While a draft, generating the month again
 * refreshes them; once issued they are fixed.
 *
 * <p>Net pay = basic &minus; attendance cut + bonuses &minus; deductions
 * ({@code ck_salary_slips_money}). The service checks what may change when;
 * this class keeps the totals in step.
 */
@Entity
@Table(name = "salary_slips")
public class SalarySlip extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "staff_id", nullable = false, updatable = false)
    private Staff staff;

    @Column(name = "slip_number", nullable = false, length = 30, updatable = false)
    private String slipNumber;

    @Column(name = "pay_period", nullable = false, length = 7, updatable = false)
    private String payPeriod;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private SalarySlipStatus status = SalarySlipStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_basis", nullable = false, length = 15)
    private DayBasis dayBasis;

    @Column(name = "lates_per_day_cut", nullable = false)
    private int latesPerDayCut;

    @Column(name = "basis_days", nullable = false)
    private int basisDays;

    @Column(name = "present_days", nullable = false)
    private int presentDays;

    @Column(name = "late_days", nullable = false)
    private int lateDays;

    @Column(name = "half_days", nullable = false)
    private int halfDays;

    @Column(name = "absent_days", nullable = false)
    private int absentDays;

    @Column(name = "leave_days", nullable = false)
    private int leaveDays;

    @Column(name = "off_days", nullable = false)
    private int offDays;

    @Column(name = "unmarked_days", nullable = false)
    private int unmarkedDays;

    @Column(name = "not_employed_days", nullable = false)
    private int notEmployedDays;

    @Column(name = "cut_days", nullable = false, precision = 5, scale = 1)
    private BigDecimal cutDays = BigDecimal.ZERO;

    @Column(name = "basic_salary", nullable = false, precision = 12, scale = 2)
    private BigDecimal basicSalary;

    @Column(name = "attendance_cut", nullable = false, precision = 12, scale = 2)
    private BigDecimal attendanceCut = BigDecimal.ZERO;

    @Column(name = "bonus_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal bonusTotal = BigDecimal.ZERO;

    @Column(name = "deduction_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal deductionTotal = BigDecimal.ZERO;

    @Column(name = "net_pay", nullable = false, precision = 12, scale = 2)
    private BigDecimal netPay;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    @Column(name = "issued_at")
    private Instant issuedAt;

    @Column(name = "issued_by")
    private Long issuedBy;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 20)
    private PaymentMethod paymentMethod;

    @Column(name = "payment_reference", length = 80)
    private String paymentReference;

    @Column(name = "paid_by")
    private Long paidBy;

    @Column(name = "expense_id")
    private Long expenseId;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by")
    private Long cancelledBy;

    @Column(name = "cancel_reason", length = 255)
    private String cancelReason;

    @OneToMany(mappedBy = "slip", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<SalarySlipLine> lines = new ArrayList<>();

    protected SalarySlip() {
        // Required by JPA.
    }

    public SalarySlip(Staff staff, String slipNumber, String payPeriod) {
        this.staff = staff;
        this.slipNumber = slipNumber;
        this.payPeriod = payPeriod;
    }

    /** Puts a month's attendance and the basic salary on the slip. Drafts only; the service checks. */
    void apply(SalaryCalculator.Figures figures, BigDecimal basic, DayBasis basis, int latesRule, Instant at) {
        this.dayBasis = basis;
        this.latesPerDayCut = latesRule;
        this.basisDays = figures.basisDays();
        this.presentDays = figures.presentDays();
        this.lateDays = figures.lateDays();
        this.halfDays = figures.halfDays();
        this.absentDays = figures.absentDays();
        this.leaveDays = figures.leaveDays();
        this.offDays = figures.offDays();
        this.unmarkedDays = figures.unmarkedDays();
        this.notEmployedDays = figures.notEmployedDays();
        this.cutDays = figures.cutDays();
        this.basicSalary = basic;
        this.attendanceCut = figures.attendanceCut();
        this.generatedAt = at;
        retotal();
    }

    SalarySlipLine addLine(SlipLineKind kind, String label, BigDecimal amount) {
        SalarySlipLine line = new SalarySlipLine(this, kind, label, amount, null);
        lines.add(line);
        retotal();
        return line;
    }

    /** A loan repayment, added by generating the month. */
    void addLoanRepayment(StaffLoan loan, BigDecimal amount) {
        lines.add(new SalarySlipLine(this, SlipLineKind.DEDUCTION,
                "Loan repayment " + loan.getLoanNumber(), amount, loan));
        retotal();
    }

    /** Takes off every loan repayment, before they are worked out again. */
    void removeLoanRepayments() {
        lines.removeIf(line -> line.getLoan() != null);
        retotal();
    }

    /** Takes off one loan's repayment: the month is skipped for it. */
    void removeLoanRepayment(Long loanId) {
        lines.removeIf(line -> line.getLoan() != null && line.getLoan().getId().equals(loanId));
        retotal();
    }

    boolean removeLine(UUID lineId) {
        boolean removed = lines.removeIf(line -> line.getUuid().equals(lineId));
        retotal();
        return removed;
    }

    /** What net pay would be with one more deduction. */
    BigDecimal netWithDeduction(BigDecimal amount) {
        return netPay.subtract(amount);
    }

    void issue(Long by, Instant at) {
        this.status = SalarySlipStatus.ISSUED;
        this.issuedBy = by;
        this.issuedAt = at;
    }

    void pay(LocalDate on, PaymentMethod method, String reference, Long by, Long expense) {
        this.status = SalarySlipStatus.PAID;
        this.paidOn = on;
        this.paymentMethod = method;
        this.paymentReference = reference;
        this.paidBy = by;
        this.expenseId = expense;
    }

    void cancel(String reason, Long by, Instant at) {
        this.status = SalarySlipStatus.CANCELLED;
        this.cancelReason = reason;
        this.cancelledBy = by;
        this.cancelledAt = at;
    }

    private void retotal() {
        BigDecimal bonus = BigDecimal.ZERO.setScale(2);
        BigDecimal deduction = BigDecimal.ZERO.setScale(2);
        for (SalarySlipLine line : lines) {
            if (line.getKind() == SlipLineKind.BONUS) {
                bonus = bonus.add(line.getAmount());
            } else {
                deduction = deduction.add(line.getAmount());
            }
        }
        this.bonusTotal = bonus;
        this.deductionTotal = deduction;
        this.netPay = basicSalary.subtract(attendanceCut).add(bonus).subtract(deduction);
    }

    public boolean isDraft() {
        return status == SalarySlipStatus.DRAFT;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Staff getStaff() {
        return staff;
    }

    public String getSlipNumber() {
        return slipNumber;
    }

    public String getPayPeriod() {
        return payPeriod;
    }

    public SalarySlipStatus getStatus() {
        return status;
    }

    public DayBasis getDayBasis() {
        return dayBasis;
    }

    public int getLatesPerDayCut() {
        return latesPerDayCut;
    }

    public int getBasisDays() {
        return basisDays;
    }

    public int getPresentDays() {
        return presentDays;
    }

    public int getLateDays() {
        return lateDays;
    }

    public int getHalfDays() {
        return halfDays;
    }

    public int getAbsentDays() {
        return absentDays;
    }

    public int getLeaveDays() {
        return leaveDays;
    }

    public int getOffDays() {
        return offDays;
    }

    public int getUnmarkedDays() {
        return unmarkedDays;
    }

    public int getNotEmployedDays() {
        return notEmployedDays;
    }

    public BigDecimal getCutDays() {
        return cutDays;
    }

    public BigDecimal getBasicSalary() {
        return basicSalary;
    }

    public BigDecimal getAttendanceCut() {
        return attendanceCut;
    }

    public BigDecimal getBonusTotal() {
        return bonusTotal;
    }

    public BigDecimal getDeductionTotal() {
        return deductionTotal;
    }

    public BigDecimal getNetPay() {
        return netPay;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public Long getIssuedBy() {
        return issuedBy;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public Long getPaidBy() {
        return paidBy;
    }

    public Long getExpenseId() {
        return expenseId;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public List<SalarySlipLine> getLines() {
        return lines;
    }
}
