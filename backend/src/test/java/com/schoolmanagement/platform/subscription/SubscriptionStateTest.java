package com.schoolmanagement.platform.subscription;

import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

/** Where a school stands, from its status and dates (owner, 2026-11-07). Grace of 7 days. */
@DisplayName("Subscription state")
class SubscriptionStateTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 7);

    private static School school(SchoolStatus status, LocalDate trialEnd, LocalDate paidUntil) {
        School s = new School("S", "S1", "s1", new Plan("P", "P", 0, "INR", null, 1, 1));
        s.setStatus(status);
        if (trialEnd != null) {
            s.setTrialEndsAt(trialEnd.atTime(23, 59, 59).atZone(ZoneId.of("Asia/Kolkata")).toInstant());
        }
        s.setPaidUntil(paidUntil);
        return s;
    }

    @Test
    @DisplayName("a trial or a paid plan is itself until its last day")
    void inside() {
        assertThat(SubscriptionState.of(school(SchoolStatus.TRIAL, TODAY, null), TODAY, 7).phase())
                .isEqualTo(SubscriptionState.Phase.TRIAL);
        SubscriptionState paid = SubscriptionState.of(school(SchoolStatus.ACTIVE, null, TODAY.plusDays(5)), TODAY, 7);
        assertThat(paid.phase()).isEqualTo(SubscriptionState.Phase.ACTIVE);
        assertThat(paid.daysLeft()).isEqualTo(5);
        assertThat(paid.readOnlyFrom()).isEqualTo(TODAY.plusDays(13));
    }

    @Test
    @DisplayName("past the end: Expired for the grace days, then Read-only, which refuses changes")
    void after() {
        SubscriptionState grace = SubscriptionState.of(school(SchoolStatus.ACTIVE, null, TODAY.minusDays(7)), TODAY, 7);
        assertThat(grace.phase()).isEqualTo(SubscriptionState.Phase.EXPIRED);
        assertThat(grace.permitsWrites()).isTrue();
        SubscriptionState readOnly = SubscriptionState.of(school(SchoolStatus.ACTIVE, null, TODAY.minusDays(8)), TODAY, 7);
        assertThat(readOnly.phase()).isEqualTo(SubscriptionState.Phase.READ_ONLY);
        assertThat(readOnly.permitsWrites()).isFalse();
        assertThat(SubscriptionState.of(school(SchoolStatus.TRIAL, TODAY.minusDays(30), null), TODAY, 7).phase())
                .isEqualTo(SubscriptionState.Phase.READ_ONLY);
    }

    @Test
    @DisplayName("suspended is suspended whatever the dates; no end date means no expiry")
    void others() {
        assertThat(SubscriptionState.of(school(SchoolStatus.SUSPENDED, null, TODAY.plusYears(1)), TODAY, 7).phase())
                .isEqualTo(SubscriptionState.Phase.SUSPENDED);
        assertThat(SubscriptionState.of(school(SchoolStatus.TRIAL, null, null), TODAY, 7).phase())
                .isEqualTo(SubscriptionState.Phase.TRIAL);
    }
}
