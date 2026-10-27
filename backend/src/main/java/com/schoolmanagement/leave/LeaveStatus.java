package com.schoolmanagement.leave;

/** Where a request stands. Mirrored by {@code ck_leave_requests_status}. */
public enum LeaveStatus {
    /** Asked for, waiting for a decision. */
    REQUESTED,
    APPROVED,
    REJECTED,
    /** Withdrawn before a decision, or cancelled before it began. */
    CANCELLED
}
