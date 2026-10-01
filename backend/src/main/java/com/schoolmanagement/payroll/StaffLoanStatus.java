package com.schoolmanagement.payroll;

/** Where a staff loan is. Mirrored by {@code ck_staff_loans_status}. */
public enum StaffLoanStatus {

    /** Recorded, waiting for a school admin. Nothing is deducted. */
    REQUESTED,
    /** Handed over; deducted from salary each month until repaid. */
    APPROVED,
    /** Repaid in full. Reopens by itself if a slip that repaid it is cancelled. */
    CLOSED,
    REJECTED,
    /** A request withdrawn before a decision. */
    CANCELLED
}
