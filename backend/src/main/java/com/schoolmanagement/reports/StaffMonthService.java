package com.schoolmanagement.reports;

import com.schoolmanagement.attendance.staff.StaffAttendance;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.staff.Staff;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Staff attendance for one month (owner, 2026-11-06), laid out like the students' Monthly attendance: staff
 * down, days across, with each person's percentage. The same day rules as the staff reports and salary: the
 * school's week, less school-wide holidays and holidays for the person's own campus, and never a day still to
 * come. Present and late count as a day, a half day as half, absent as none; leave is left out of the
 * percentage, as excused days are for students. With nothing marked there is no percentage.
 */
@Service
public class StaffMonthService {

    /** One day of one person's month. {@code status} is null when not marked. */
    public record Day(LocalDate date, StaffAttendanceStatus status, boolean working) {
    }

    public record Row(UUID staffId, String employeeNumber, String name, String designation, List<Day> days,
                      int present, int late, int halfDay, int absent, int leave, int countedDays, String percentage) {
    }

    public record Month(String month, LocalDate from, LocalDate to, List<LocalDate> dates, List<Row> rows,
                        int schoolDays, int schoolDaysSoFar) {
    }

    private final StaffWorkingDays days;

    StaffMonthService(StaffWorkingDays days) {
        this.days = days;
    }

    @Transactional(readOnly = true)
    public Month month(String month) {
        YearMonth ym;
        try {
            ym = YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw new BusinessRuleException("Choose a month, for example 2026-11");
        }
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();
        StaffWorkingDays.Month loaded = days.load(new ReportParameters(Map.of("from", from.toString(), "to", to.toString())));
        List<LocalDate> dates = from.datesUntil(to.plusDays(1)).toList();

        int schoolDays = (int) dates.stream().filter(d -> loaded.week().isWorkingDay(d.getDayOfWeek())
                && loaded.holidays().stream().noneMatch(h -> h.getHolidayDate().equals(d) && h.getCampus() == null)).count();
        int soFar = (int) dates.stream().filter(d -> !d.isAfter(loaded.today()) && loaded.week().isWorkingDay(d.getDayOfWeek())
                && loaded.holidays().stream().noneMatch(h -> h.getHolidayDate().equals(d) && h.getCampus() == null)).count();

        List<Row> rows = new ArrayList<>();
        for (Staff staff : loaded.staff()) {
            int present = 0, late = 0, half = 0, absent = 0, leave = 0;
            List<Day> cells = new ArrayList<>();
            for (LocalDate day : dates) {
                // As on the students' page: a school day still to come is a working day, just not marked yet.
                Long campusId = staff.getCampus() == null ? null : staff.getCampus().getId();
                boolean working = loaded.week().isWorkingDay(day.getDayOfWeek()) && loaded.holidays().stream()
                        .noneMatch(h -> h.getHolidayDate().equals(day)
                                && (h.getCampus() == null || java.util.Objects.equals(h.getCampus().getId(), campusId)));
                StaffAttendance mark = loaded.on(staff, day);
                StaffAttendanceStatus status = mark == null ? null : mark.getStatus();
                cells.add(new Day(day, status, working || mark != null));
                if (status == null) {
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
            int counted = present + late + half + absent;
            String percentage = counted == 0 ? null : BigDecimal.valueOf(present + late + half * 0.5)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(counted), 2, RoundingMode.HALF_UP)
                    .toPlainString();
            rows.add(new Row(staff.getUuid(), staff.getEmployeeNumber(), staff.fullName(), staff.getDesignation(), cells,
                    present, late, half, absent, leave, counted, percentage));
        }
        return new Month(ym.toString(), from, to, dates, rows, schoolDays, soFar);
    }
}
