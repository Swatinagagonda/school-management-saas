package com.schoolmanagement.attendance;

/**
 * How a student's day is recorded (ATT-2).
 *
 * <p>Persisted as a STRING, never an ordinal: an ordinal encodes position, so
 * inserting a value in the middle would silently reassign the meaning of every
 * stored row -- and on an attendance register that means rewriting history.
 */
public enum AttendanceStatus {

    PRESENT,

    ABSENT,

    /** Arrived after the register closed. Counts as attending. */
    LATE,

    /** Attended part of the day. Counts as half. */
    HALF_DAY,

    /** Authorised absence: sick leave, a family event. Not counted against the student. */
    EXCUSED;

    /**
     * How much of a day this status is worth when computing a percentage.
     *
     * <p>A half day counting as 0.5 is the reason the percentage is computed
     * from a weight rather than a simple COUNT of present rows.
     */
    public double attendanceWeight() {
        return switch (this) {
            case PRESENT, LATE -> 1.0;
            case HALF_DAY -> 0.5;
            case ABSENT, EXCUSED -> 0.0;
        };
    }

    /**
     * Whether this day counts towards the denominator of the percentage.
     *
     * <p>EXCUSED is deliberately excluded from BOTH sides: an authorised
     * absence should neither reward nor punish. Counting it in the denominator
     * would drag down the percentage of a child who was granted leave, which
     * is precisely the unfairness the status exists to avoid.
     */
    public boolean countsTowardsTotal() {
        return this != EXCUSED;
    }

    /** Whether a guardian should be told (ATT-8). */
    public boolean isNotifiableAbsence() {
        return this == ABSENT;
    }
}
