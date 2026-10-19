package com.schoolmanagement.attendance;

import com.schoolmanagement.common.error.BusinessRuleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The attendance range cap, with every date chosen here.
 *
 * <p>No Spring, no database, no real clock. The rule broke because a date
 * arrived, so the tests fix the date with a {@link Clock} and derive "today"
 * from it. A test that asked the machine what day it was would pass the day
 * it was written and fail months later for reasons nobody would connect to
 * this code.
 *
 * <p>Session used throughout: 1 April 2026 to 31 March 2027, 365 days.
 */
@DisplayName("The attendance range cap")
class AttendanceRangeTest {

    private static final LocalDate SESSION_START = LocalDate.of(2026, 4, 1);
    private static final LocalDate SESSION_END = LocalDate.of(2027, 3, 31);

    /** Noon in India on the given day, as a fixed clock. */
    private static LocalDate onIndianDay(String day) {
        return LocalDate.now(Clock.fixed(
                Instant.parse(day + "T06:30:00Z"), ZoneId.of("Asia/Kolkata")));
    }

    @ParameterizedTest(name = "day {0} of the session is allowed")
    @CsvSource({"1", "200", "201", "250", "365"})
    @DisplayName("a range from session start to any day of the session is accepted")
    void acceptsAnyDayOfTheSession(int day) {
        LocalDate today = SESSION_START.plusDays(day - 1L);

        assertThatCode(() -> AttendanceRange.requireWithinCap(SESSION_START, today))
                .describedAs("session start to %s, day %d", today, day)
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("day 250 of the session, pinned: 6 December 2026")
    void dayTwoFiftyIsPinned() {
        LocalDate today = onIndianDay("2026-12-06");
        // Arithmetic guard: if this stops being day 250, every other assertion
        // here is testing a different day than its name says.
        assertThatCode(() -> AttendanceRange.requireWithinCap(SESSION_START, today))
                .doesNotThrowAnyException();
        org.assertj.core.api.Assertions.assertThat(
                java.time.temporal.ChronoUnit.DAYS.between(SESSION_START, today) + 1)
                .isEqualTo(250);
    }

    @Test
    @DisplayName("the last day of the session, pinned: 31 March 2027")
    void lastDayIsPinned() {
        LocalDate today = onIndianDay("2027-03-31");
        org.assertj.core.api.Assertions.assertThat(today).isEqualTo(SESSION_END);
        assertThatCode(() -> AttendanceRange.requireWithinCap(SESSION_START, today))
                .describedAs("the whole session, start to last day")
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a leap-year session, 366 days inclusive, fits exactly")
    void leapYearSessionFitsExactly() {
        // 1 April 2027 to 31 March 2028 spans 29 February 2028.
        assertThatCode(() -> AttendanceRange.requireWithinCap(
                LocalDate.of(2027, 4, 1), LocalDate.of(2028, 3, 31)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("one day past a leap-year session is refused")
    void oneDayTooLongIsRefused() {
        assertThatThrownBy(() -> AttendanceRange.requireWithinCap(
                LocalDate.of(2027, 4, 1), LocalDate.of(2028, 4, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cannot exceed 366 days");
    }

    @Test
    @DisplayName("a range longer than any session is still refused")
    void twoYearsIsRefused() {
        // The cap exists to stop a decade of registers being asked for at once.
        assertThatThrownBy(() -> AttendanceRange.requireWithinCap(SESSION_START, SESSION_START.plusYears(2)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("a backwards range is refused as a date problem, not a length problem")
    void backwardsIsRefused() {
        assertThatThrownBy(() -> AttendanceRange.requireWithinCap(SESSION_END, SESSION_START))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("start date must not be after");
    }
}
