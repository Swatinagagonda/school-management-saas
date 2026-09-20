package com.schoolmanagement.people.staff;

/**
 * Employment state.
 *
 * <p>Mirrored by a CHECK constraint on staff.status. Persisted as a STRING,
 * never an ordinal.
 */
public enum StaffStatus {

    ACTIVE,

    /** Temporarily away. Still employed, still on payroll. */
    ON_LEAVE,

    /** Left voluntarily. */
    RESIGNED,

    /** Employment ended by the school. */
    TERMINATED,

    /** Suspended pending an outcome. Cannot sign in. */
    SUSPENDED;

    /** Whether this person is currently working and should appear in pickers. */
    public boolean isCurrentlyEmployed() {
        return this == ACTIVE || this == ON_LEAVE;
    }

    /**
     * Whether a linked login should remain usable.
     *
     * <p>Someone who has left must not keep access to student records, so
     * changing status here deactivates their account too.
     */
    public boolean permitsSystemAccess() {
        return this == ACTIVE || this == ON_LEAVE;
    }
}
