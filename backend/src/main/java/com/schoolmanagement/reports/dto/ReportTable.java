package com.schoolmanagement.reports.dto;

import java.util.List;
import java.util.Map;

/**
 * A report's result as JSON: headline figures, then rows.
 *
 * <p>One shape for all five reports, so the hub renders any of them with one
 * table component. The cells are pre-formatted strings rather than typed
 * values because that is what a report is -- a rendering. Money is already a
 * two-decimal string everywhere in this API for the reason {@code Money}
 * explains, dates are ISO, and a client that re-derived any of it could
 * disagree with the CSV of the same report.
 *
 * @param truncated whether rows were cut short; see {@link #JSON_ROW_LIMIT}
 */
public record ReportTable(
        String reportId,
        String title,
        List<ReportColumn> columns,
        List<SummaryItem> summary,
        List<List<String>> rows,
        int rowCount,
        boolean truncated,
        Map<String, String> appliedParameters
) {

    /**
     * How many rows the JSON form of a report will return.
     *
     * <p>The browser is not the right place for ten thousand rows: it is a
     * payload nobody scrolls and a table nobody reads. Past this the response
     * says so and points at the CSV, which streams and has no limit. The cap
     * is on the JSON path only -- see {@code ReportService}.
     */
    public static final int JSON_ROW_LIMIT = 1000;
}
