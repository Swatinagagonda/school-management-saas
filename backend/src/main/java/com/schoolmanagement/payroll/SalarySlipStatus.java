package com.schoolmanagement.payroll;

/**
 * Where a salary slip is. Mirrored by {@code ck_salary_slips_status}.
 */
public enum SalarySlipStatus {

    /** Worked out, not yet promised: generating the month again refreshes it. */
    DRAFT,
    /** Locked. The figures no longer change. */
    ISSUED,
    PAID,
    /** Withdrawn after issue, with a reason. Kept, never deleted. */
    CANCELLED
}
