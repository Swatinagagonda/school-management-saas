package com.schoolmanagement.reports;

import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.SummaryItem;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * The CSV sink: every row goes to the socket and is then forgotten.
 *
 * <p>This is where the memory guarantee actually lives. Nothing accumulates,
 * so the export of a forty-thousand-row payment register costs one row of
 * heap rather than forty thousand -- provided the query feeding it also
 * streams, which is why the two large reports select a {@code Stream} instead
 * of a {@code List}.
 *
 * <p>Rows are flushed in batches rather than one at a time. Flushing per row
 * makes a syscall per student; never flushing means a large export sits in the
 * buffer with the client showing no progress.
 */
final class CsvRowSink implements RowSink {

    /** Rows between flushes: enough to amortise the syscall, small enough to feel live. */
    private static final int FLUSH_EVERY = 200;

    private final CsvWriter writer;
    private final List<ReportColumn> columns;
    private int written;

    CsvRowSink(CsvWriter writer, List<ReportColumn> columns) {
        this.writer = writer;
        this.columns = columns;
    }

    /**
     * Writes the summary as {@code label,value} pairs, then a blank line, then
     * the header row.
     *
     * <p>Put above the table rather than beside it because a spreadsheet's
     * first row is its header: totals in a sixth column would be read as a
     * column of the data, and sorting the table would scatter them.
     */
    @Override
    public void summary(List<SummaryItem> items) {
        try {
            for (SummaryItem item : items) {
                writer.row(List.of(item.label(), item.value()));
            }
            if (!items.isEmpty()) {
                writer.row(List.of());
            }
            writer.row(columns.stream().map(ReportColumn::header).toList());
        } catch (IOException e) {
            throw new UncheckedIOException("Failed writing the CSV header", e);
        }
    }

    @Override
    public void row(List<String> cells) {
        try {
            writer.row(cells);
            if (++written % FLUSH_EVERY == 0) {
                writer.flush();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed writing a CSV row", e);
        }
    }
}
