package com.schoolmanagement.attendance.staff.dto;

import com.schoolmanagement.attendance.staff.AttendanceSource;
import com.schoolmanagement.attendance.staff.SiteCheck;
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

    /**
     * @param status   null when nobody has marked this person today
     * @param scanFrom where the scan came from; null for a day marked by hand
     */
    public record Entry(
            UUID staffId,
            String employeeNumber,
            String name,
            String designation,
            String photoUrl,
            StaffAttendanceStatus status,
            Instant checkInAt,
            AttendanceSource source,
            String remarks,
            ScanFrom scanFrom
    ) {
    }

    /**
     * What a scan presented. Coordinates are kept on the record but not sent
     * to the screen: the distance says what matters.
     *
     * @param address        the address it arrived from
     * @param distanceMeters how far the phone said it was from school; null without a position
     * @param accuracyMeters how sure the phone said it was
     * @param via            which check let it through
     */
    public record ScanFrom(String address, Integer distanceMeters, Integer accuracyMeters, SiteCheck.Via via) {
    }
}
