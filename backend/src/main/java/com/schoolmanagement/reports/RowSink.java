package com.schoolmanagement.reports;

import com.schoolmanagement.reports.dto.SummaryItem;

import java.util.List;

/**
 * Where a report puts its output, without knowing what happens to it.
 *
 * <p>This is the whole reason a report is written once rather than twice. The
 * CSV sink writes each row to the socket and forgets it; the JSON sink keeps
 * rows in a list up to a limit. The report cannot tell the difference, so the
 * two formats cannot drift apart -- a column added for the screen is in the
 * export by construction, which is the bug this interface exists to prevent.
 *
 * <p>Nothing here throws a checked exception. A report is a query and a
 * formatting loop; making every {@code row()} call handle an
 * {@code IOException} it can do nothing about would put a try/catch in the
 * middle of five readable loops. The CSV sink wraps the real failure and the
 * controller lets it propagate.
 */
public interface RowSink {

    /**
     * The headline figures. Called at most once, before any row.
     *
     * <p>Before, because a stream cannot go back: the CSV sink has already
     * sent the summary block and the header line by the time the first row is
     * written, and nothing can be prepended afterwards.
     */
    void summary(List<SummaryItem> items);

    /** One row of the table, in column order. */
    void row(List<String> cells);
}
