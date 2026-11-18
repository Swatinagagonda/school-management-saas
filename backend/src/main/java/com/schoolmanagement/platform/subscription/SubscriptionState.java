package com.schoolmanagement.platform.subscription;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/**
 * Where a school stands, worked out from its stored status and its dates
 * (owner, 2026-11-07). Nothing here is stored: "Expired" is simply a trial
 * end or paid-until date in the past, so no nightly job has to flip it.
 *
 * <ul>
 *   <li>TRIAL / ACTIVE: within the trial, or paid up.</li>
 *   <li>EXPIRED: the end date has passed but the grace days have not: full use, with a warning.</li>
 *   <li>READ_ONLY: past the grace days. The school can sign in, view and download, and change nothing.</li>
 *   <li>SUSPENDED: stopped by the Super Admin.</li>
 * </ul>
 *
 * @param endsOn       the last day of the trial or of the paid period; null when there is none
 * @param readOnlyFrom the first read-only day; null when there is no end date
 * @param daysLeft     days from today to {@code endsOn} (negative once passed); null without an end date
 */
public record SubscriptionState(Phase phase, LocalDate endsOn, LocalDate readOnlyFrom, Integer daysLeft) {

    public enum Phase { TRIAL, ACTIVE, EXPIRED, READ_ONLY, SUSPENDED }

    public static SubscriptionState of(School school, LocalDate today, int graceDays) {
        if (school.isDemo()) {
            // The demo school has no plan dates: it never expires, never warns,
            // never shows a read-only banner (owner, 2026-11-09). Its saves are
            // refused by the demo rule in ReadOnlyInterceptor instead.
            return new SubscriptionState(Phase.ACTIVE, null, null, null);
        }
        SchoolStatus status = school.getStatus();
        if (status == SchoolStatus.SUSPENDED || status == SchoolStatus.CANCELLED) {
            return new SubscriptionState(Phase.SUSPENDED, endOf(school), null, null);
        }
        boolean trial = status == SchoolStatus.TRIAL;
        LocalDate end = endOf(school);
        if (end == null) {
            return new SubscriptionState(trial ? Phase.TRIAL : Phase.ACTIVE, null, null, null);
        }
        int left = (int) ChronoUnit.DAYS.between(today, end);
        LocalDate readOnlyFrom = end.plusDays(graceDays + 1L);
        Phase phase;
        if (!today.isAfter(end)) {
            phase = trial ? Phase.TRIAL : Phase.ACTIVE;
        } else if (today.isBefore(readOnlyFrom)) {
            phase = Phase.EXPIRED;
        } else {
            phase = Phase.READ_ONLY;
        }
        return new SubscriptionState(phase, end, readOnlyFrom, left);
    }

    /** The trial's last day for a school on trial, else its paid-until date. */
    public static LocalDate endOf(School school) {
        if (school.getStatus() == SchoolStatus.TRIAL) {
            Instant trialEnd = school.getTrialEndsAt();
            return trialEnd == null ? null : LocalDate.ofInstant(trialEnd, zone(school));
        }
        return school.getPaidUntil();
    }

    public static ZoneId zone(School school) {
        try {
            return ZoneId.of(school.getTimezone());
        } catch (RuntimeException e) {
            return ZoneId.of("Asia/Kolkata");
        }
    }

    /** Whether the school may still save changes. */
    public boolean permitsWrites() {
        return phase != Phase.READ_ONLY && phase != Phase.SUSPENDED;
    }
}
