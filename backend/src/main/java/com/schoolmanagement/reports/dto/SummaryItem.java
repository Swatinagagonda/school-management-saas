package com.schoolmanagement.reports.dto;

/**
 * A headline figure shown above the table -- "Collected: 412,500.00".
 *
 * <p>Carried separately from the rows because it is not a row: totals that
 * were appended as a final line would sort, filter and export as though they
 * were data, which is how a total ends up inside a sum of itself.
 */
public record SummaryItem(String label, String value) {
}
