package com.schoolmanagement.people.enrollment;

/**
 * Where an enrolment stands.
 *
 * <p>An enrolment is never deleted: attendance, invoices and results all
 * reference it, so it is closed out rather than removed.
 */
public enum EnrollmentStatus {

    /** Currently in this section. Counts towards section capacity. */
    ENROLLED,

    /** Moved to another section or class within this school. */
    TRANSFERRED_OUT,

    /** Finished the session normally. */
    COMPLETED,

    /** Left before the session ended. */
    WITHDRAWN;

    /** Whether this enrolment occupies a place in its section. */
    public boolean occupiesSeat() {
        return this == ENROLLED;
    }
}
