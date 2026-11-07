package com.schoolmanagement.platform.subscription;

import com.schoolmanagement.common.audit.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A payment for a school's plan (owner, 2026-11-07). Recorded by hand by the
 * Super Admin today ({@code MANUAL}); a gateway would record {@code GATEWAY}
 * rows in the same table later.
 */
@Entity
@Table(name = "subscription_payments")
public class SubscriptionPayment extends BaseEntity {

    public enum Method { UPI, BANK }

    public enum Source { MANUAL, GATEWAY }

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "school_id", nullable = false, updatable = false)
    private Long schoolId;

    @Column(name = "plan_id", nullable = false, updatable = false)
    private Long planId;

    @Column(name = "period_months", nullable = false, updatable = false)
    private int periodMonths;

    @Column(name = "amount_minor", nullable = false, updatable = false)
    private long amountMinor;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 10, updatable = false)
    private Method method;

    @Column(name = "reference", nullable = false, length = 100, updatable = false)
    private String reference;

    @Column(name = "paid_on", nullable = false, updatable = false)
    private LocalDate paidOn;

    @Column(name = "paid_until", nullable = false, updatable = false)
    private LocalDate paidUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 10, updatable = false)
    private Source source = Source.MANUAL;

    @Column(name = "recorded_by", length = 150, updatable = false)
    private String recordedBy;

    protected SubscriptionPayment() {
    }

    public SubscriptionPayment(Long schoolId, Long planId, int periodMonths, long amountMinor, Method method,
                               String reference, LocalDate paidOn, LocalDate paidUntil, String recordedBy) {
        this.schoolId = schoolId;
        this.planId = planId;
        this.periodMonths = periodMonths;
        this.amountMinor = amountMinor;
        this.method = method;
        this.reference = reference;
        this.paidOn = paidOn;
        this.paidUntil = paidUntil;
        this.recordedBy = recordedBy;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Long getSchoolId() {
        return schoolId;
    }

    public Long getPlanId() {
        return planId;
    }

    public int getPeriodMonths() {
        return periodMonths;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getCurrency() {
        return currency;
    }

    public Method getMethod() {
        return method;
    }

    public String getReference() {
        return reference;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public LocalDate getPaidUntil() {
        return paidUntil;
    }

    public Source getSource() {
        return source;
    }

    public String getRecordedBy() {
        return recordedBy;
    }
}
