package com.schoolmanagement.reports;

import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportDefinition;

import java.util.List;

/**
 * One report: what it is, what columns it has, and how to produce its rows.
 *
 * <p>Implementations are Spring beans. {@code ReportService} collects them all
 * and keys them by {@link ReportDefinition#id()}, so adding a report is adding
 * a class -- the catalogue, the JSON endpoint, the CSV export and the hub's
 * form all pick it up with no further wiring. There is no registry to forget
 * to update.
 *
 * <p>{@code produce} is called inside a read-only transaction that stays open
 * for the whole of a CSV download. See {@code ReportService} for why that is
 * load-bearing rather than incidental.
 */
public interface Report {

    ReportDefinition definition();

    /** The columns, in order. Used for the JSON shape and the CSV header alike. */
    List<ReportColumn> columns();

    /**
     * Runs the query and pushes the result into the sink.
     *
     * <p>Implementations must call {@link RowSink#summary} before the first
     * {@link RowSink#row}, and must not hold rows in a collection of their own:
     * a report that builds a list and then pushes it has quietly undone the
     * streaming the CSV path depends on.
     */
    void produce(ReportParameters parameters, RowSink sink);
}
