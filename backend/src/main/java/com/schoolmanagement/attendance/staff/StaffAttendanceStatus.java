package com.schoolmanagement.attendance.staff;

/**
 * A staff member's day. Mirrored by {@code ck_staff_attendance_status}.
 */
public enum StaffAttendanceStatus {

    PRESENT,
    /** Arrived after the school's "late after" time. */
    LATE,
    HALF_DAY,
    ABSENT,
    /** Approved leave: away, but not absent without notice. */
    LEAVE;

    /** Whether this person was at school, which is what the running count shows. */
    public boolean isAtSchool() {
        return this == PRESENT || this == LATE || this == HALF_DAY;
    }
}
