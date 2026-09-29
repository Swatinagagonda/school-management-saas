package com.schoolmanagement.attendance.staff.dto;

import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * The answer to one scan, shown for under a second before the next.
 *
 * <p>Staff fields are present for MARKED, ALREADY_MARKED and NOT_ACTIVE, so
 * the person scanning can glance at the photo; absent otherwise.
 *
 * @param atSchoolToday how many staff are marked at school today: the running count
 * @param message       one line for the screen
 */
public record ScanResult(
        ScanOutcome outcome,
        StaffAttendanceStatus status,
        UUID staffId,
        String name,
        String designation,
        String photoUrl,
        Instant checkInAt,
        long atSchoolToday,
        String message
) {
}
