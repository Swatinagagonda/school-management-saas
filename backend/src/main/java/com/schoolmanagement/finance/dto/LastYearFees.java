package com.schoolmanagement.finance.dto;

/**
 * Class fees: last school year's fee lists, ready to copy into this one (owner, 2026-12-07).
 *
 * @param sessionName last school year's name; null when there is none
 * @param lists       its active class fee lists
 * @param copyable    how many of them a class has no fee list for this year yet
 */
public record LastYearFees(String sessionName, int lists, int copyable) {
}
