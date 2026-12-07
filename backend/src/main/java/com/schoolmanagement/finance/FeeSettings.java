package com.schoolmanagement.finance;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * One school's fee preferences: the late-fee rule and what a voucher prints
 * about paying at the bank.
 *
 * <p>At most one row per school ({@code uq_fee_settings_school}). A school
 * that has never saved any has no row, and {@link LateFeeRule#NONE} applies.
 */
@Entity
@Table(name = "fee_settings")
public class FeeSettings extends TenantAware {

    @Enumerated(EnumType.STRING)
    @Column(name = "late_fee_mode", nullable = false, length = 10)
    private LateFeeMode lateFeeMode = LateFeeMode.NONE;

    @Column(name = "late_fee_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal lateFeeAmount = BigDecimal.ZERO;

    @Column(name = "late_fee_grace_days", nullable = false)
    private int lateFeeGraceDays;

    @Column(name = "late_fee_max", precision = 12, scale = 2)
    private BigDecimal lateFeeMax;

    @Column(name = "bank_name", length = 120)
    private String bankName;

    @Column(name = "bank_account_name", length = 120)
    private String bankAccountName;

    @Column(name = "bank_account_number", length = 40)
    private String bankAccountNumber;

    @Column(name = "bank_ifsc", length = 20)
    private String bankIfsc;

    @Column(name = "bank_branch", length = 120)
    private String bankBranch;

    @Column(name = "upi_id", length = 80)
    private String upiId;

    @Column(name = "voucher_note", length = 500)
    private String voucherNote;

    // ------------------------------------------------ payment plans (V79, 2026-12-07)

    /** The plans the school allows, comma-separated: MONTHLY,TWO_TERMS,YEARLY. */
    @Column(name = "allowed_plans", nullable = false, length = 60)
    private String allowedPlans = "MONTHLY,TWO_TERMS,YEARLY";

    @Enumerated(EnumType.STRING)
    @Column(name = "default_plan", nullable = false, length = 20)
    private FeePlan defaultPlan = FeePlan.MONTHLY;

    @Column(name = "billing_months", nullable = false)
    private short billingMonths = 12;

    @Column(name = "term1_due")
    private java.time.LocalDate term1Due;

    @Column(name = "term2_due")
    private java.time.LocalDate term2Due;

    public java.util.Set<FeePlan> getAllowedPlans() {
        java.util.Set<FeePlan> plans = java.util.EnumSet.noneOf(FeePlan.class);
        for (String name : allowedPlans.split(",")) {
            if (!name.isBlank()) {
                plans.add(FeePlan.valueOf(name.trim()));
            }
        }
        return plans;
    }

    public void setAllowedPlans(java.util.Set<FeePlan> plans) {
        this.allowedPlans = String.join(",", plans.stream().sorted().map(FeePlan::name).toList());
    }

    public FeePlan getDefaultPlan() {
        return defaultPlan;
    }

    public void setDefaultPlan(FeePlan defaultPlan) {
        this.defaultPlan = defaultPlan;
    }

    public int getBillingMonths() {
        return billingMonths;
    }

    public void setBillingMonths(int billingMonths) {
        this.billingMonths = (short) billingMonths;
    }

    public java.time.LocalDate getTerm1Due() {
        return term1Due;
    }

    public void setTerm1Due(java.time.LocalDate term1Due) {
        this.term1Due = term1Due;
    }

    public java.time.LocalDate getTerm2Due() {
        return term2Due;
    }

    public void setTerm2Due(java.time.LocalDate term2Due) {
        this.term2Due = term2Due;
    }

    public LateFeeRule lateFeeRule() {
        return new LateFeeRule(lateFeeMode, lateFeeAmount, lateFeeGraceDays, lateFeeMax);
    }

    public void setLateFeeRule(LateFeeRule rule) {
        this.lateFeeMode = rule.mode();
        this.lateFeeAmount = rule.amount();
        this.lateFeeGraceDays = rule.graceDays();
        this.lateFeeMax = rule.max();
    }

    public String getBankName() {
        return bankName;
    }

    public void setBankName(String bankName) {
        this.bankName = bankName;
    }

    public String getBankAccountName() {
        return bankAccountName;
    }

    public void setBankAccountName(String bankAccountName) {
        this.bankAccountName = bankAccountName;
    }

    public String getBankAccountNumber() {
        return bankAccountNumber;
    }

    public void setBankAccountNumber(String bankAccountNumber) {
        this.bankAccountNumber = bankAccountNumber;
    }

    public String getBankIfsc() {
        return bankIfsc;
    }

    public void setBankIfsc(String bankIfsc) {
        this.bankIfsc = bankIfsc;
    }

    public String getBankBranch() {
        return bankBranch;
    }

    public void setBankBranch(String bankBranch) {
        this.bankBranch = bankBranch;
    }

    public String getUpiId() {
        return upiId;
    }

    public void setUpiId(String upiId) {
        this.upiId = upiId;
    }

    public String getVoucherNote() {
        return voucherNote;
    }

    public void setVoucherNote(String voucherNote) {
        this.voucherNote = voucherNote;
    }
}
