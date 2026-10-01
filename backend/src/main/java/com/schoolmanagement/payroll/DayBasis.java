package com.schoolmanagement.payroll;

/**
 * What one day's pay is. Mirrored by {@code ck_payroll_day_basis}.
 */
public enum DayBasis {

    /** Basic salary divided by the days in the month; weekly offs and holidays are paid days. */
    CALENDAR_DAYS,
    /** Basic salary divided by the school's working days that month. */
    WORKING_DAYS
}
