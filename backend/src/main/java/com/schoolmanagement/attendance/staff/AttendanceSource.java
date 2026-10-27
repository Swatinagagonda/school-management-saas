package com.schoolmanagement.attendance.staff;

/** How a staff attendance row was made. Mirrored by {@code ck_staff_attendance_source}. */
public enum AttendanceSource {
    /** An ID card scanned at check-in. */
    QR,
    /** Marked by hand on the staff attendance screen. */
    MANUAL,
    /** "Leave", from an approved leave request; taken back if the leave is cancelled before the day. */
    LEAVE
}
