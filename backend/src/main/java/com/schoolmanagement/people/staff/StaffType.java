package com.schoolmanagement.people.staff;

/**
 * What kind of employee this is.
 *
 * <p>Mirrored by a CHECK constraint on staff.staff_type.
 */
public enum StaffType {

    /** Can be assigned to classes and subjects, and can mark attendance. */
    TEACHING,

    /** Support staff: librarians, drivers, cleaners. */
    NON_TEACHING,

    /** Office and management staff: accountants, front desk, principals. */
    ADMIN;

    /** Whether this employee can hold teaching assignments (Phase 8). */
    public boolean canTeach() {
        return this == TEACHING;
    }
}
