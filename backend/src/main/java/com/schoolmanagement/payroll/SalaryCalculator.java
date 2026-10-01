package com.schoolmanagement.payroll;

import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.function.Predicate;

/**
 * One month's attendance turned into pay. Pure arithmetic: no database, no
 * clock, so every rule here is tested on its own.
 *
 * <p>The rules, in the order they apply to each day of the month:
 * <ol>
 *   <li>Before the joining date: not employed. Under {@link DayBasis#CALENDAR_DAYS}
 *       every such day costs a day's pay; under {@link DayBasis#WORKING_DAYS}
 *       only the working ones do, because only they were going to be paid.</li>
 *   <li>A weekly off or a holiday: paid, whatever the register says.</li>
 *   <li>A working day: absent costs a day, a half day costs half a day, and
 *       present, late and leave are paid. A day nobody marked is paid -- it
 *       is not fair to cut pay for a day nobody recorded -- and is counted,
 *       so the register can be put right first.</li>
 * </ol>
 * Then every {@code latesPerDayCut} late arrivals cost one more day, when the
 * school has switched that on. The days cut can never be more than the days
 * the month is paid over, so the attendance cut never exceeds the basic.
 *
 * <p>The cut is worked out once, as basic &times; days cut &divide; days, and
 * rounded once to the paisa. Rounding a day's rate first and multiplying it
 * would drift by up to a paisa a day.
 */
public final class SalaryCalculator {

    private static final BigDecimal HALF = new BigDecimal("0.5");

    private SalaryCalculator() {
    }

    /** What a month's attendance comes to. */
    public record Figures(
            int basisDays,
            int presentDays,
            int lateDays,
            int halfDays,
            int absentDays,
            int leaveDays,
            int offDays,
            int unmarkedDays,
            int notEmployedDays,
            BigDecimal cutDays,
            BigDecimal attendanceCut,
            BigDecimal earned
    ) {
    }

    /**
     * @param basic          monthly basic salary
     * @param month          the month being paid
     * @param basis          what one day's pay is
     * @param latesPerDayCut every this many late arrivals cost a day; 0 is off
     * @param isOffDay       a weekly off or a holiday for this person
     * @param joiningDate    when they started; null if unknown (treated as long ago)
     * @param register       the month's attendance, by date; a missing date is unmarked
     */
    public static Figures work(BigDecimal basic, YearMonth month, DayBasis basis, int latesPerDayCut,
                               Predicate<LocalDate> isOffDay, LocalDate joiningDate,
                               Map<LocalDate, StaffAttendanceStatus> register) {
        int workingDays = 0;
        int present = 0;
        int late = 0;
        int half = 0;
        int absent = 0;
        int leave = 0;
        int off = 0;
        int unmarked = 0;
        int notEmployed = 0;

        for (LocalDate day = month.atDay(1); !day.isAfter(month.atEndOfMonth()); day = day.plusDays(1)) {
            boolean offDay = isOffDay.test(day);
            if (!offDay) {
                workingDays++;
            }
            if (joiningDate != null && day.isBefore(joiningDate)) {
                if (basis == DayBasis.CALENDAR_DAYS || !offDay) {
                    notEmployed++;
                }
                continue;
            }
            if (offDay) {
                off++;
                continue;
            }
            StaffAttendanceStatus status = register.get(day);
            if (status == null) {
                unmarked++;
                continue;
            }
            switch (status) {
                case PRESENT -> present++;
                case LATE -> late++;
                case HALF_DAY -> half++;
                case ABSENT -> absent++;
                case LEAVE -> leave++;
            }
        }

        int basisDays = basis == DayBasis.CALENDAR_DAYS ? month.lengthOfMonth() : workingDays;

        BigDecimal cutDays = BigDecimal.valueOf(absent + notEmployed)
                .add(HALF.multiply(BigDecimal.valueOf(half)));
        if (latesPerDayCut > 0) {
            cutDays = cutDays.add(BigDecimal.valueOf(late / latesPerDayCut));
        }
        cutDays = cutDays.min(BigDecimal.valueOf(basisDays)).setScale(1, RoundingMode.UNNECESSARY);

        BigDecimal cut = basisDays == 0
                ? BigDecimal.ZERO.setScale(2)
                : basic.multiply(cutDays).divide(BigDecimal.valueOf(basisDays), 2, RoundingMode.HALF_UP);

        return new Figures(basisDays, present, late, half, absent, leave, off, unmarked, notEmployed,
                cutDays, cut, basic.subtract(cut).setScale(2, RoundingMode.UNNECESSARY));
    }
}
