package com.schoolmanagement.platform.admin;

import com.schoolmanagement.platform.subscription.SubscriptionPayment;
import com.schoolmanagement.platform.subscription.SubscriptionState;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** What the Super Admin pages send and receive (owner, 2026-11-07). */
public final class PlatformDtos {

    private PlatformDtos() {
    }

    /** One school in the list. {@code phase} is worked out from the dates (see {@link SubscriptionState}). */
    public record SchoolRow(UUID id, String schoolId, String name, String adminEmail, String planCode, String planName,
                            SubscriptionState.Phase phase, LocalDate trialEndsOn, LocalDate paidUntil,
                            Integer daysLeft, long students, Instant lastLogin, boolean test) {
    }

    public record HistoryEntry(String action, String detail, String doneBy, Instant doneAt) {
    }

    public record SchoolDetail(SchoolRow school, String phone, String city, Instant registeredAt, String notes,
                               LocalDate readOnlyFrom, List<HistoryEntry> history, List<PaymentRow> payments) {
    }

    public record TrialRequest(@NotNull @Min(1) @Max(365) Integer days) {
    }

    public record TrialPreview(LocalDate currentEnd, LocalDate newEnd) {
    }

    public record PlanChange(@NotBlank String planCode) {
    }

    public record SuspendRequest(@Size(max = 300) String reason) {
    }

    public record NotesRequest(@Size(max = 5000) String notes) {
    }

    public record TestFlagRequest(@NotNull Boolean test) {
    }

    public record EndingSoon(SchoolRow school, LocalDate endsOn, int daysLeft, String what) {
    }

    // ---- Payments

    public record PaymentPreview(UUID schoolUuid, String schoolId, String schoolName, String planCode, String planName,
                                 LocalDate currentEnd, LocalDate newPaidUntil, String suggestedAmount) {
    }

    /**
     * Record a payment and activate the school, in one step.
     *
     * @param amount    rupees, e.g. "5000" or "5000.50"
     * @param paidOn    the day the money arrived; today when empty
     */
    public record RecordPayment(@NotNull UUID schoolUuid,
                                @NotBlank String planCode,
                                @NotNull @Min(1) @Max(60) Integer periodMonths,
                                @NotNull BigDecimal amount,
                                @NotNull SubscriptionPayment.Method method,
                                @NotBlank @Size(max = 100) String reference,
                                LocalDate paidOn) {
    }

    public record PaymentRow(UUID id, LocalDate paidOn, UUID schoolUuid, String schoolId, String schoolName,
                             String planName, int periodMonths, String amount, String currency,
                             SubscriptionPayment.Method method, String reference, LocalDate paidUntil,
                             String recordedBy) {
    }

    /** Totals over every payment, whatever the filters: received ever, this month, this year. */
    public record PaymentTotals(String total, String thisMonth, String thisYear, long count) {
    }

    public record PaymentPage(PaymentTotals totals, List<PaymentRow> rows, long totalElements, int page, int size) {
    }

    public record SchoolTotal(UUID schoolUuid, String schoolId, String schoolName, String total, long payments,
                              LocalDate lastPaidOn, LocalDate paidUntil) {
    }

    // ---- Platform settings

    public record PlatformSettingsView(int defaultTrialDays, int graceDays, int warningDays) {
    }

    public record PlatformSettingsUpdate(@NotNull @Min(0) @Max(365) Integer defaultTrialDays,
                                         @NotNull @Min(0) @Max(90) Integer graceDays,
                                         @NotNull @Min(0) @Max(90) Integer warningDays) {
    }
}
