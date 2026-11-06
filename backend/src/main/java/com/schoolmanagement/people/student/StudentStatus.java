package com.schoolmanagement.people.student;

/**
 * Where a student stands with the school.
 *
 * <p>Mirrored by a CHECK constraint on students.status. Persisted as a STRING,
 * never an ordinal: an ordinal encodes position, so inserting a value in the
 * middle would silently reassign the meaning of every stored row.
 */
public enum StudentStatus {

    /** Currently studying. Counts towards the plan's student limit. */
    ACTIVE,

    /** Temporarily not attending. Retained, not billed. */
    INACTIVE,

    /** Completed their studies. */
    GRADUATED,

    /** Moved to another school. */
    TRANSFERRED,

    /** Left before completing. */
    WITHDRAWN;

    /** Whether this student should appear in day-to-day operational screens. */
    public boolean isCurrentlyEnrolled() {
        return this == ACTIVE;
    }

    /** Left the school: Passed out (GRADUATED), Transferred or Withdrawn. Never deleted; listed as former. */
    public boolean hasLeft() {
        return this == GRADUATED || this == TRANSFERRED || this == WITHDRAWN;
    }
}
