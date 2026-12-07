package com.schoolmanagement.finance.dto;

/**
 * Fee setup's guide (owner, 2026-12-07): one-time and annual items (an admission fee, a yearly charge) are billed
 * with the school year's first month only. When that month has passed without bills, they were never charged.
 *
 * @param firstMonth       the school year's first month, '2026-04'; null without a current school year
 * @param hasYearlyItems   an active class fee list has a one-time or annual item
 * @param firstMonthBilled any fee bill exists for that month
 * @param firstMonthPassed today is after that month
 */
public record FirstMonthCheck(String firstMonth, boolean hasYearlyItems, boolean firstMonthBilled,
                              boolean firstMonthPassed) {
}
