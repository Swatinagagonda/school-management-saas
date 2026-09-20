package com.schoolmanagement.attendance;

/** Why the school is closed. Mirrored by a CHECK constraint on holidays. */
public enum HolidayType {

    /** A national or regional public holiday. */
    PUBLIC,

    RELIGIOUS,

    /** The school's own closure: a founder's day, a sports event. */
    SCHOOL,

    /** Unplanned: weather, security, a utility failure. */
    EMERGENCY
}
