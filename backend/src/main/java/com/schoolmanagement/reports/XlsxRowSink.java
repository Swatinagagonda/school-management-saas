package com.schoolmanagement.reports;

import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.dhatim.fastexcel.Worksheet;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.List;

/**
 * Writes a report into an Excel sheet as it is produced, with every row (owner, 2026-11-06: Excel replaces
 * the CSV, so it must carry everything the CSV did). Headline figures first, then the header row and the
 * rows. Money and counts go in as numbers, so the sheet adds up; anything else as text, as on screen.
 */
final class XlsxRowSink implements RowSink {

    private static final int FLUSH_EVERY = 500;

    private final Worksheet sheet;
    private final List<ReportColumn> columns;
    private int next;

    XlsxRowSink(Worksheet sheet, List<ReportColumn> columns) {
        this.sheet = sheet;
        this.columns = columns;
    }

    @Override
    public void summary(List<SummaryItem> items) {
        for (SummaryItem item : items) {
            sheet.value(next, 0, item.label());
            sheet.style(next, 0).bold().set();
            sheet.value(next, 1, item.value());
            next++;
        }
        if (!items.isEmpty()) {
            next++;
        }
        for (int c = 0; c < columns.size(); c++) {
            sheet.value(next, c, columns.get(c).header());
            sheet.style(next, c).bold().fillColor("F3F4F6").set();
            sheet.width(c, Math.min(Math.max(columns.get(c).header().length() + 4, 12), 40));
        }
        next++;
    }

    @Override
    public void row(List<String> cells) {
        for (int c = 0; c < cells.size() && c < columns.size(); c++) {
            String value = cells.get(c);
            if (value == null || value.isEmpty()) {
                continue;
            }
            ReportColumn column = columns.get(c);
            BigDecimal number = column.align() == ReportColumn.Align.RIGHT ? number(value) : null;
            if (number != null) {
                sheet.value(next, c, number);
                if (column.money()) {
                    sheet.style(next, c).format("#,##0.00").set();
                }
            } else {
                sheet.value(next, c, value);
            }
        }
        if (++next % FLUSH_EVERY == 0) {
            try {
                sheet.flush();
            } catch (IOException e) {
                throw new UncheckedIOException("Failed writing the Excel rows", e);
            }
        }
    }

    private static BigDecimal number(String value) {
        try {
            return new BigDecimal(value.strip().replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
