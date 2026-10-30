package com.schoolmanagement.leave;

import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceSettings;
import com.schoolmanagement.attendance.Holiday;
import com.schoolmanagement.attendance.HolidayRepository;
import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.people.staff.Staff;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Which days of a leave are working days, counted the way salary and the
 * register count them: the school's weekly offs, and holidays for the whole
 * school or for the campus (the person's own, or their class's), are skipped.
 * A half day is 0.5.
 */
@Component
public class LeaveDays {

    /** A day in the range that is not leave, and why. */
    public record Skipped(LocalDate date, String why) {
    }

    /** The working days in a range and the days skipped. */
    public record Count(BigDecimal days, List<LocalDate> working, List<Skipped> skipped) {
    }

    private final AttendanceCalendarService calendar;
    private final HolidayRepository holidays;

    public LeaveDays(AttendanceCalendarService calendar, HolidayRepository holidays) {
        this.calendar = calendar;
        this.holidays = holidays;
    }

    public Count forStaff(Staff staff, LocalDate from, LocalDate to, boolean halfDay) {
        return count(staff.getCampus() == null ? null : staff.getCampus().getId(), from, to, halfDay);
    }

    /** A student's school days: the holidays of their class's campus, as the register uses. Full days only. */
    public Count forSection(Section section, LocalDate from, LocalDate to) {
        SchoolClass schoolClass = section == null ? null : section.getSchoolClass();
        Long campusId = schoolClass == null || schoolClass.getCampus() == null ? null : schoolClass.getCampus().getId();
        return count(campusId, from, to, false);
    }

    private Count count(Long campusId, LocalDate from, LocalDate to, boolean halfDay) {
        AttendanceSettings week = calendar.settings();
        List<Holiday> inRange = holidays.findAllByHolidayDateBetweenOrderByHolidayDateAsc(from, to);

        List<LocalDate> working = new ArrayList<>();
        List<Skipped> skipped = new ArrayList<>();
        for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
            LocalDate d = day;
            Optional<Holiday> holiday = inRange.stream()
                    .filter(h -> h.getHolidayDate().equals(d)
                            && (h.getCampus() == null || Objects.equals(h.getCampus().getId(), campusId)))
                    .findFirst();
            if (!week.isWorkingDay(day.getDayOfWeek())) {
                skipped.add(new Skipped(day, day.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ENGLISH)));
            } else if (holiday.isPresent()) {
                skipped.add(new Skipped(day, holiday.get().getName()));
            } else {
                working.add(day);
            }
        }
        BigDecimal days = halfDay && working.size() == 1
                ? new BigDecimal("0.5")
                : BigDecimal.valueOf(working.size()).setScale(1);
        return new Count(days, working, skipped);
    }
}
