package com.schoolmanagement.reports;

import com.schoolmanagement.reports.dto.ReportTable;
import com.schoolmanagement.reports.dto.SummaryItem;

import java.util.ArrayList;
import java.util.List;

/**
 * The JSON sink: keeps rows in memory, but only up to the limit.
 *
 * <p>It keeps counting after it stops keeping. {@code rowCount} is therefore
 * the true size of the result and {@code truncated} says the list is shorter
 * than that -- so the hub can report "1,000 of 4,812 shown, export for the
 * rest" rather than quietly presenting a thousand rows as the whole answer.
 */
final class CollectingRowSink implements RowSink {

    private final List<List<String>> rows = new ArrayList<>();
    private List<SummaryItem> summary = List.of();
    private int total;

    @Override
    public void summary(List<SummaryItem> items) {
        this.summary = List.copyOf(items);
    }

    @Override
    public void row(List<String> cells) {
        total++;
        if (rows.size() < ReportTable.JSON_ROW_LIMIT) {
            rows.add(List.copyOf(cells));
        }
    }

    List<List<String>> rows() {
        return rows;
    }

    List<SummaryItem> summaryItems() {
        return summary;
    }

    int total() {
        return total;
    }

    boolean truncated() {
        return total > rows.size();
    }
}
