package com.schoolmanagement.platform.school;

/**
 * Lifecycle of a tenant.
 *
 * <p>Persisted as a STRING, never as an ordinal: an ordinal encodes position,
 * so inserting a value into the middle of this enum would silently reassign
 * the meaning of every stored row.
 *
 * <p>Mirrored by a CHECK constraint on schools.status, so a value that never
 * passed through the application still cannot be invalid.
 */
public enum SchoolStatus {

    /** Evaluating, full access, time limited. */
    TRIAL,

    /** Paying and in good standing. */
    ACTIVE,

    /** Payment failed. Still readable; a grace period applies. */
    PAST_DUE,

    /** Access withdrawn. Users are refused login with a distinct message. */
    SUSPENDED,

    /** Closed. Retained for the data-retention window, then deleted. */
    CANCELLED;

    /** Whether users of a school in this state may sign in at all. */
    public boolean permitsLogin() {
        return this == TRIAL || this == ACTIVE || this == PAST_DUE;
    }

    /** Whether the school may still create and modify records. */
    public boolean permitsWrites() {
        return this == TRIAL || this == ACTIVE;
    }
}
