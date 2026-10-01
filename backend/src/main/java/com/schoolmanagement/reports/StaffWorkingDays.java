package com.schoolmanagement.reports;

import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceSettings;
import com.schoolmanagement.attendance.Holiday;
import com.schoolmanagement.attendance.HolidayRepository;
import com.schoolmanagement.attendance.staff.StaffAttendance;
import com.schoolmanagement.attendance.staff.StaffAttendanceRepository;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.platform.school.SchoolClock;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What the two staff attendance reports share: the staff, a range of the
 * register, and which days were working days for each person.
 *
 * <p>Working days follow the same rule as salary: the school's week, less
 * school-wide holidays and holidays for the person's own campus. A day after
 * today is not a working day yet, so it is never "not marked".
 */
@Component
class StaffWorkingDays {

    /** About three months: enough for a term, small enough to stay quick. */
    static final int MAX_DAYS = 93;

    private final StaffRepository staffRepository;
    private final StaffAttendanceRepository attendance;
    private final AttendanceCalendarService calendar;
    private final HolidayRepository holidays;
    private final SchoolClock clock;

    StaffWorkingDays(StaffRepository staffRepository, StaffAttendanceRepository attendance,
                     AttendanceCalendarService calendar, HolidayRepository holidays, SchoolClock clock) {
        this.staffRepository = staffRepository;
        this.attendance = attendance;
        this.calendar = calendar;
        this.holidays = holidays;
        this.clock = clock;
    }

    /** The range, the active staff, the register and the calendar, loaded once. */
    Month load(ReportParameters parameters) {
        LocalDate from = parameters.requiredDate("from");
        LocalDate to = parameters.requiredDate("to");
        parameters.requireOrderedRange(from, to);
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
            throw new BusinessRuleException("Choose at most %d days at a time".formatted(MAX_DAYS));
        }

        Map<Long, Map<LocalDate, StaffAttendance>> register = new HashMap<>();
        for (StaffAttendance day : attendance.findBetween(from, to)) {
            register.computeIfAbsent(day.getStaff().getId(), id -> new HashMap<>())
                    .put(day.getAttendanceDate(), day);
        }
        return new Month(from, to, clock.today(),
                staffRepository.findAllByStatusAndDeletedAtIsNullOrderByFirstNameAscLastNameAsc(StaffStatus.ACTIVE),
                register, calendar.settings(), holidays.findAllByHolidayDateBetweenOrderByHolidayDateAsc(from, to));
    }

    /** The time of day a scan was made, on the school's clock. */
    LocalTime entryTime(StaffAttendance day) {
        return day.getCheckInAt() == null ? null : day.getCheckInAt().atZone(clock.zone()).toLocalTime();
    }

    record Month(LocalDate from, LocalDate to, LocalDate today, List<Staff> staff,
                 Map<Long, Map<LocalDate, StaffAttendance>> register,
                 AttendanceSettings week, List<Holiday> holidays) {

        /** A working day for this person that has already come. */
        boolean isWorkingDay(Staff staff, LocalDate day) {
            if (day.isAfter(today) || !week.isWorkingDay(day.getDayOfWeek())) {
                return false;
            }
            Long campusId = staff.getCampus() == null ? null : staff.getCampus().getId();
            return holidays.stream().noneMatch(h -> h.getHolidayDate().equals(day)
                    && (h.getCampus() == null || Objects.equals(h.getCampus().getId(), campusId)));
        }

        StaffAttendance on(Staff staff, LocalDate day) {
            return register.getOrDefault(staff.getId(), Map.of()).get(day);
        }
    }
}
