package com.schoolmanagement.iam.user;

/**
 * Account lifecycle.
 *
 * <p>Mirrored by a CHECK constraint on users.status.
 */
public enum UserStatus {

    /** Invited but has not set a password yet. */
    PENDING,

    ACTIVE,

    /** Deactivated by an administrator. */
    SUSPENDED,

    /** Locked by repeated failed logins. Clears when locked_until passes. */
    LOCKED;

    public boolean permitsLogin() {
        return this == ACTIVE;
    }
}
