package com.schoolmanagement.payroll;

import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

import static com.schoolmanagement.attendance.staff.StaffAttendanceStatus.ABSENT;
import static com.schoolmanagement.attendance.staff.StaffAttendanceStatus.HALF_DAY;
import static com.schoolmanagement.attendance.staff.StaffAttendanceStatus.LATE;
import static com.schoolmanagement.attendance.staff.StaffAttendanceStatus.LEAVE;
import static com.schoolmanagement.attendance.staff.StaffAttendanceStatus.PRESENT;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The pay arithmetic on its own.
 *
 * <p>August 2026 has 31 days and starts on a Saturday; with Sunday off it
 * has five Sundays (2, 9, 16, 23, 30) and 26 working days.
 */
@DisplayName("Salary arithmetic")
class SalaryCalculatorTest {

    private static final YearMonth AUGUST = YearMonth.of(2026, 8);
    private static final Predicate<LocalDate> SUNDAYS = day -> day.getDayOfWeek() == DayOfWeek.SUNDAY;
    private static final BigDecimal BASIC = new BigDecimal("31000.00");

    private static LocalDate aug(int day) {
        return AUGUST.atDay(day);
    }

    /** Every working day present, then the given changes. */
    private static Map<LocalDate, StaffAttendanceStatus> register(Object... changes) {
        Map<LocalDate, StaffAttendanceStatus> days = new HashMap<>();
        for (int d = 1; d <= 31; d++) {
            if (!SUNDAYS.test(aug(d))) {
                days.put(aug(d), PRESENT);
            }
        }
        for (int i = 0; i < changes.length; i += 2) {
            LocalDate day = aug((Integer) changes[i]);
            if (changes[i + 1] == null) {
                days.remove(day);
            } else {
                days.put(day, (StaffAttendanceStatus) changes[i + 1]);
            }
        }
        return days;
    }

    private static SalaryCalculator.Figures calendar(Map<LocalDate, StaffAttendanceStatus> days) {
        return SalaryCalculator.work(BASIC, AUGUST, DayBasis.CALENDAR_DAYS, 0, SUNDAYS, null, days);
    }

    @Test
    @DisplayName("a full month at work is the full basic")
    void fullMonth() {
        var figures = calendar(register());

        assertThat(figures.basisDays()).isEqualTo(31);
        assertThat(figures.presentDays()).isEqualTo(26);
        assertThat(figures.offDays()).isEqualTo(5);
        assertThat(figures.cutDays()).isEqualByComparingTo("0");
        assertThat(figures.earned()).isEqualByComparingTo("31000.00");
    }

    @Test
    @DisplayName("each absent day costs basic / days in the month")
    void absent() {
        var figures = calendar(register(4, ABSENT, 5, ABSENT));

        assertThat(figures.absentDays()).isEqualTo(2);
        assertThat(figures.attendanceCut()).isEqualByComparingTo("2000.00");
        assertThat(figures.earned()).isEqualByComparingTo("29000.00");
    }

    @Test
    @DisplayName("a half day costs half a day; leave and late are paid")
    void halfLeaveLate() {
        var figures = calendar(register(4, HALF_DAY, 5, LEAVE, 6, LATE));

        assertThat(figures.halfDays()).isEqualTo(1);
        assertThat(figures.leaveDays()).isEqualTo(1);
        assertThat(figures.lateDays()).isEqualTo(1);
        assertThat(figures.cutDays()).isEqualByComparingTo("0.5");
        assertThat(figures.attendanceCut()).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("a weekly off or holiday is paid even if someone marked it absent")
    void offDaysPaid() {
        Map<LocalDate, StaffAttendanceStatus> days = register();
        days.put(aug(2), ABSENT);
        Predicate<LocalDate> sundaysAndIndependenceDay = SUNDAYS.or(day -> day.equals(aug(15)));
        days.put(aug(15), ABSENT);

        var figures = SalaryCalculator.work(BASIC, AUGUST, DayBasis.CALENDAR_DAYS, 0,
                sundaysAndIndependenceDay, null, days);

        assertThat(figures.offDays()).isEqualTo(6);
        assertThat(figures.absentDays()).isZero();
        assertThat(figures.earned()).isEqualByComparingTo("31000.00");
    }

    @Test
    @DisplayName("a day nobody marked is paid, and counted so the register can be fixed")
    void unmarkedPaid() {
        var figures = calendar(register(10, null, 11, null));

        assertThat(figures.unmarkedDays()).isEqualTo(2);
        assertThat(figures.earned()).isEqualByComparingTo("31000.00");
    }

    @Test
    @DisplayName("joining mid-month: days before joining are not paid")
    void joinedMidMonth() {
        var figures = SalaryCalculator.work(BASIC, AUGUST, DayBasis.CALENDAR_DAYS, 0, SUNDAYS,
                aug(17), register());

        assertThat(figures.notEmployedDays()).isEqualTo(16);
        assertThat(figures.attendanceCut()).isEqualByComparingTo("16000.00");
        assertThat(figures.earned()).isEqualByComparingTo("15000.00");
    }

    @Test
    @DisplayName("on a working-day basis, a day is basic / working days, and only working days before joining count")
    void workingDays() {
        var full = SalaryCalculator.work(new BigDecimal("26000.00"), AUGUST, DayBasis.WORKING_DAYS, 0,
                SUNDAYS, null, register(4, ABSENT));
        assertThat(full.basisDays()).isEqualTo(26);
        assertThat(full.attendanceCut()).isEqualByComparingTo("1000.00");

        // Aug 1 (Sat) to Aug 16 (Sun) holds 13 working days: 16 days less three Sundays.
        var joined = SalaryCalculator.work(new BigDecimal("26000.00"), AUGUST, DayBasis.WORKING_DAYS, 0,
                SUNDAYS, aug(17), register());
        assertThat(joined.notEmployedDays()).isEqualTo(13);
        assertThat(joined.earned()).isEqualByComparingTo("13000.00");
    }

    @Test
    @DisplayName("every N late arrivals cost a day when the school switches it on")
    void lateRule() {
        Map<LocalDate, StaffAttendanceStatus> days = register(3, LATE, 4, LATE, 5, LATE, 6, LATE, 7, LATE,
                8, LATE, 10, LATE);

        var off = SalaryCalculator.work(BASIC, AUGUST, DayBasis.CALENDAR_DAYS, 0, SUNDAYS, null, days);
        var everyThree = SalaryCalculator.work(BASIC, AUGUST, DayBasis.CALENDAR_DAYS, 3, SUNDAYS, null, days);

        assertThat(off.cutDays()).isEqualByComparingTo("0");
        assertThat(everyThree.lateDays()).isEqualTo(7);
        assertThat(everyThree.cutDays()).isEqualByComparingTo("2");
        assertThat(everyThree.attendanceCut()).isEqualByComparingTo("2000.00");
    }

    @Test
    @DisplayName("the cut is rounded once, to the paisa")
    void rounding() {
        var figures = SalaryCalculator.work(new BigDecimal("25000.00"), AUGUST, DayBasis.CALENDAR_DAYS, 0,
                SUNDAYS, null, register(4, ABSENT));

        // 25000 / 31 = 806.4516...
        assertThat(figures.attendanceCut()).isEqualByComparingTo("806.45");
        assertThat(figures.earned()).isEqualByComparingTo("24193.55");
    }

    @Test
    @DisplayName("a month absent costs at most the whole basic, never more")
    void neverBelowZero() {
        Map<LocalDate, StaffAttendanceStatus> days = new HashMap<>();
        for (int d = 1; d <= 31; d++) {
            days.put(aug(d), ABSENT);
        }
        var figures = SalaryCalculator.work(BASIC, AUGUST, DayBasis.WORKING_DAYS, 1, day -> false, aug(10), days);

        assertThat(figures.cutDays()).isEqualByComparingTo("31");
        assertThat(figures.earned()).isEqualByComparingTo("0.00");
    }
}
