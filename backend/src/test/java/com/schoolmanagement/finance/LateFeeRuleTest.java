package com.schoolmanagement.finance;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Late-fee rule arithmetic")
class LateFeeRuleTest {

    private static final LocalDate DUE = LocalDate.of(2026, 4, 10);

    private static LateFeeRule rule(LateFeeMode mode, String amount, int grace, String max) {
        return new LateFeeRule(mode, new BigDecimal(amount), grace, max == null ? null : new BigDecimal(max));
    }

    @Test
    @DisplayName("no rule means no fine, however late")
    void none() {
        assertThat(LateFeeRule.NONE.fineOn(DUE, DUE.plusYears(1))).isEqualByComparingTo("0");
        assertThat(LateFeeRule.NONE.isActive()).isFalse();
    }

    @Test
    @DisplayName("a fixed fine is charged once the grace days have passed, and never grows")
    void fixed() {
        LateFeeRule fixed = rule(LateFeeMode.FIXED, "200.00", 5, null);

        assertThat(fixed.fineOn(DUE, DUE)).isEqualByComparingTo("0");
        // The 15th is the fifth day of grace: still free.
        assertThat(fixed.fineOn(DUE, LocalDate.of(2026, 4, 15))).isEqualByComparingTo("0");
        assertThat(fixed.fineOn(DUE, LocalDate.of(2026, 4, 16))).isEqualByComparingTo("200.00");
        assertThat(fixed.fineOn(DUE, LocalDate.of(2026, 9, 1))).isEqualByComparingTo("200.00");
        assertThat(fixed.firstLateDay(DUE)).isEqualTo(LocalDate.of(2026, 4, 16));
    }

    @Test
    @DisplayName("a per-day fine counts only the days after the grace period")
    void perDay() {
        LateFeeRule daily = rule(LateFeeMode.PER_DAY, "10.00", 5, null);

        assertThat(daily.fineOn(DUE, LocalDate.of(2026, 4, 16))).isEqualByComparingTo("10.00");
        assertThat(daily.fineOn(DUE, LocalDate.of(2026, 4, 25))).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("a per-day fine stops at the maximum")
    void capped() {
        LateFeeRule daily = rule(LateFeeMode.PER_DAY, "10.00", 0, "250.00");

        assertThat(daily.fineOn(DUE, DUE.plusDays(20))).isEqualByComparingTo("200.00");
        assertThat(daily.fineOn(DUE, DUE.plusDays(90))).isEqualByComparingTo("250.00");
    }

    @Test
    @DisplayName("with no grace, the day after the due date is the first late day")
    void noGrace() {
        LateFeeRule fixed = rule(LateFeeMode.FIXED, "50.00", 0, null);

        assertThat(fixed.fineOn(DUE, DUE)).isEqualByComparingTo("0");
        assertThat(fixed.fineOn(DUE, DUE.plusDays(1))).isEqualByComparingTo("50.00");
        assertThat(fixed.firstDayFine()).isEqualByComparingTo("50.00");
    }

    @Test
    @DisplayName("a zero amount is treated as no rule")
    void zeroAmount() {
        assertThat(rule(LateFeeMode.FIXED, "0.00", 0, null).isActive()).isFalse();
    }
}
