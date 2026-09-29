package com.schoolmanagement.attendance.staff.dto;

import com.schoolmanagement.attendance.staff.AttendanceSource;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * Every active staff member and their day: the manual register, and the list
 * the scan screen counts against.
 *
 * @param atSchool how many are present, late or on a half day
 */
public record StaffDayBoard(
        LocalDate date,
        LocalTime lateAfter,
        long atSchool,
        long notMarked,
        List<Entry> staff
) {

    /** @param status null when nobody has marked this person today */
    public record Entry(
            UUID staffId,
            String employeeNumber,
            String name,
            String designation,
            String photoUrl,
            StaffAttendanceStatus status,
            Instant checkInAt,
            AttendanceSource source,
            String remarks
    ) {
    }
}
