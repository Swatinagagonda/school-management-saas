package com.schoolmanagement.messaging;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A school's parent alert settings. At most one row per school; a school
 * without one uses these defaults (owner decisions, 2026-10-06): every alert
 * on, WhatsApp then SMS, fee reminders 3 days before, the day after, then
 * weekly up to 3 times, no overdue reminders to a student exempt from late
 * fees, quiet from 9 pm to 8 am, and at most 500 messages a day.
 */
@Entity
@Table(name = "messaging_settings")
public class MessagingSettings extends TenantAware {

    @Column(name = "absence_enabled", nullable = false)
    private boolean absenceEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "absence_route", nullable = false, length = 20)
    private AlertRoute absenceRoute = AlertRoute.WHATSAPP_THEN_SMS;

    @Column(name = "fee_reminders_enabled", nullable = false)
    private boolean feeRemindersEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "fee_route", nullable = false, length = 20)
    private AlertRoute feeRoute = AlertRoute.WHATSAPP_THEN_SMS;

    @Column(name = "results_enabled", nullable = false)
    private boolean resultsEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "results_route", nullable = false, length = 20)
    private AlertRoute resultsRoute = AlertRoute.WHATSAPP_THEN_SMS;

    @Column(name = "reminder_days_before", nullable = false)
    private int reminderDaysBefore = 3;

    @Column(name = "overdue_repeat_days", nullable = false)
    private int overdueRepeatDays = 7;

    @Column(name = "overdue_max", nullable = false)
    private int overdueMax = 3;

    @Column(name = "remind_late_fee_exempt", nullable = false)
    private boolean remindLateFeeExempt;

    @Column(name = "quiet_from", nullable = false)
    private LocalTime quietFrom = LocalTime.of(21, 0);

    @Column(name = "quiet_until", nullable = false)
    private LocalTime quietUntil = LocalTime.of(8, 0);

    /** "Payment received" after an online payment; by the fee reminders' channel. */
    @Column(name = "payment_receipts_enabled", nullable = false)
    private boolean paymentReceiptsEnabled = true;

    /** Homework (owner, 2026-11-06): one message each evening at this time, for the next school day. */
    @Column(name = "homework_enabled", nullable = false)
    private boolean homeworkEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "homework_route", nullable = false, length = 20)
    private AlertRoute homeworkRoute = AlertRoute.WHATSAPP_THEN_SMS;

    @Column(name = "homework_send_at", nullable = false)
    private LocalTime homeworkSendAt = LocalTime.of(18, 0);

    /** The school day the evening homework message was last sent for; never twice for one day. */
    @Column(name = "homework_sent_for")
    private LocalDate homeworkSentFor;

    @Column(name = "daily_cap", nullable = false)
    private int dailyCap = 500;

    @Column(name = "cap_warned_on")
    private LocalDate capWarnedOn;

    /** Whether this alert is switched on. */
    public boolean enabled(ParentAlert alert) {
        return switch (alert) {
            case ABSENCE -> absenceEnabled;
            case FEE_DUE_SOON, FEE_OVERDUE -> feeRemindersEnabled;
            case RESULTS_PUBLISHED -> resultsEnabled;
            case PAYMENT_RECEIVED -> paymentReceiptsEnabled;
            case HOMEWORK -> homeworkEnabled;
        };
    }

    /** The channel rule for this alert. */
    public AlertRoute route(ParentAlert alert) {
        return switch (alert) {
            case ABSENCE -> absenceRoute;
            case FEE_DUE_SOON, FEE_OVERDUE, PAYMENT_RECEIVED -> feeRoute;
            case RESULTS_PUBLISHED -> resultsRoute;
            case HOMEWORK -> homeworkRoute;
        };
    }

    public boolean isAbsenceEnabled() {
        return absenceEnabled;
    }

    public void setAbsenceEnabled(boolean absenceEnabled) {
        this.absenceEnabled = absenceEnabled;
    }

    public AlertRoute getAbsenceRoute() {
        return absenceRoute;
    }

    public void setAbsenceRoute(AlertRoute absenceRoute) {
        this.absenceRoute = absenceRoute;
    }

    public boolean isFeeRemindersEnabled() {
        return feeRemindersEnabled;
    }

    public void setFeeRemindersEnabled(boolean feeRemindersEnabled) {
        this.feeRemindersEnabled = feeRemindersEnabled;
    }

    public AlertRoute getFeeRoute() {
        return feeRoute;
    }

    public void setFeeRoute(AlertRoute feeRoute) {
        this.feeRoute = feeRoute;
    }

    public boolean isResultsEnabled() {
        return resultsEnabled;
    }

    public void setResultsEnabled(boolean resultsEnabled) {
        this.resultsEnabled = resultsEnabled;
    }

    public AlertRoute getResultsRoute() {
        return resultsRoute;
    }

    public void setResultsRoute(AlertRoute resultsRoute) {
        this.resultsRoute = resultsRoute;
    }

    public int getReminderDaysBefore() {
        return reminderDaysBefore;
    }

    public void setReminderDaysBefore(int reminderDaysBefore) {
        this.reminderDaysBefore = reminderDaysBefore;
    }

    public int getOverdueRepeatDays() {
        return overdueRepeatDays;
    }

    public void setOverdueRepeatDays(int overdueRepeatDays) {
        this.overdueRepeatDays = overdueRepeatDays;
    }

    public int getOverdueMax() {
        return overdueMax;
    }

    public void setOverdueMax(int overdueMax) {
        this.overdueMax = overdueMax;
    }

    public boolean isRemindLateFeeExempt() {
        return remindLateFeeExempt;
    }

    public void setRemindLateFeeExempt(boolean remindLateFeeExempt) {
        this.remindLateFeeExempt = remindLateFeeExempt;
    }

    public LocalTime getQuietFrom() {
        return quietFrom;
    }

    public void setQuietFrom(LocalTime quietFrom) {
        this.quietFrom = quietFrom;
    }

    public LocalTime getQuietUntil() {
        return quietUntil;
    }

    public void setQuietUntil(LocalTime quietUntil) {
        this.quietUntil = quietUntil;
    }

    public boolean isPaymentReceiptsEnabled() {
        return paymentReceiptsEnabled;
    }

    public void setPaymentReceiptsEnabled(boolean paymentReceiptsEnabled) {
        this.paymentReceiptsEnabled = paymentReceiptsEnabled;
    }

    public boolean isHomeworkEnabled() {
        return homeworkEnabled;
    }

    public void setHomeworkEnabled(boolean homeworkEnabled) {
        this.homeworkEnabled = homeworkEnabled;
    }

    public AlertRoute getHomeworkRoute() {
        return homeworkRoute;
    }

    public void setHomeworkRoute(AlertRoute homeworkRoute) {
        this.homeworkRoute = homeworkRoute;
    }

    public LocalTime getHomeworkSendAt() {
        return homeworkSendAt;
    }

    public void setHomeworkSendAt(LocalTime homeworkSendAt) {
        this.homeworkSendAt = homeworkSendAt;
    }

    public LocalDate getHomeworkSentFor() {
        return homeworkSentFor;
    }

    public void setHomeworkSentFor(LocalDate homeworkSentFor) {
        this.homeworkSentFor = homeworkSentFor;
    }

    public int getDailyCap() {
        return dailyCap;
    }

    public void setDailyCap(int dailyCap) {
        this.dailyCap = dailyCap;
    }

    public LocalDate getCapWarnedOn() {
        return capWarnedOn;
    }

    public void setCapWarnedOn(LocalDate capWarnedOn) {
        this.capWarnedOn = capWarnedOn;
    }
}
