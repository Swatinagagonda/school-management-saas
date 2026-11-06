package com.schoolmanagement.reports;

import com.schoolmanagement.common.pdf.PdfLetterhead;
import com.schoolmanagement.common.pdf.PdfText;
import com.schoolmanagement.reports.dto.ReportColumn;
import com.schoolmanagement.reports.dto.ReportTable;
import com.schoolmanagement.reports.dto.SummaryItem;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * A report as a PDF file (owner, 2026-11-06): the shared letterhead, watermark and "Printed on … by …", the
 * report's name and headline figures, then its table with the header row on every page. Landscape when the
 * table is wide. The same rows as on screen, so the same 1000-row cap; the CSV has every row.
 */
final class ReportPdf {

    private static final float MARGIN = 36;
    private static final float CELL_PAD = 4;
    private static final float SIZE = 8.5f;
    private static final float LINE = 11;
    private static final Color HEADER_FILL = new Color(243, 244, 246);

    private ReportPdf() {
    }

    static byte[] write(PdfLetterhead.Head head, ReportTable table) {
        boolean wide = table.columns().size() > 6;
        PDRectangle size = wide ? new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()) : PDRectangle.A4;
        float left = MARGIN;
        float right = size.getWidth() - MARGIN;
        float bottom = MARGIN + 24;

        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle(table.title());
            document.getDocumentInformation().setCreator("EasyFlowSchool");
            PdfText text = new PdfText(document);
            PdfLetterhead.Images images = PdfLetterhead.images(document, head);
            float[] widths = widths(text, table, right - left);

            List<List<String>> rows = table.rows();
            int next = 0;
            boolean first = true;
            do {
                PDPage page = new PDPage(size);
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    PdfLetterhead.watermark(text, content, head, images, size);
                    float y = size.getHeight() - MARGIN;
                    if (first) {
                        y = PdfLetterhead.draw(text, content, head, images, left, right, y) - 26;
                        text.draw(content, table.title(), left, y, 15, true, PdfLetterhead.INK);
                        if (!table.summary().isEmpty()) {
                            y -= 16;
                            String figures = table.summary().stream()
                                    .map(s -> s.label() + ": " + shown(s))
                                    .collect(Collectors.joining("     "));
                            text.drawFitted(content, figures, left, y, right - left, 9.5f, 7, false, PdfLetterhead.INK);
                        }
                        y -= 14;
                        String count = table.truncated()
                                ? "First %d of %d rows. The CSV has every row.".formatted(rows.size(), table.rowCount())
                                : table.rowCount() == 1 ? "1 row" : table.rowCount() + " rows";
                        text.draw(content, count, left, y, 8.5f, false, PdfLetterhead.MUTED);
                        y -= 12;
                        first = false;
                    }
                    y = headerRow(text, content, table.columns(), widths, left, y);
                    while (next < rows.size()) {
                        List<PdfText.Lines> cells = cells(text, table.columns(), rows.get(next), widths);
                        int lines = cells.stream().mapToInt(c -> Math.max(1, c.lines().size())).max().orElse(1);
                        float height = lines * LINE + CELL_PAD * 2;
                        if (y - height < bottom) {
                            break;
                        }
                        drawRow(text, content, table.columns(), cells, widths, left, y, false);
                        y -= height;
                        rule(content, left, right, y);
                        next++;
                    }
                }
            } while (next < rows.size());
            if (rows.isEmpty()) {
                PDPage page = document.getPage(0);
                try (PDPageContentStream content = new PDPageContentStream(document, page,
                        PDPageContentStream.AppendMode.APPEND, true, true)) {
                    text.draw(content, "No rows for these choices.", left, size.getHeight() / 2, 10, false,
                            PdfLetterhead.MUTED);
                }
            }

            int pages = document.getNumberOfPages();
            for (int i = 0; i < pages; i++) {
                try (PDPageContentStream content = new PDPageContentStream(document, document.getPage(i),
                        PDPageContentStream.AppendMode.APPEND, true, true)) {
                    PdfLetterhead.footer(text, content, head, left, right, MARGIN, i + 1, pages);
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Each column's share of the width: by its longest text, within limits, so names get room. */
    private static float[] widths(PdfText text, ReportTable table, float total) {
        int n = table.columns().size();
        float[] want = new float[n];
        for (int c = 0; c < n; c++) {
            float w = text.width(table.columns().get(c).header(), SIZE, true);
            for (int r = 0; r < Math.min(table.rows().size(), 200); r++) {
                List<String> row = table.rows().get(r);
                if (c < row.size() && row.get(c) != null) {
                    w = Math.max(w, text.width(cell(table.columns().get(c), row.get(c)), SIZE, false));
                }
            }
            want[c] = Math.min(Math.max(w + CELL_PAD * 2, 40), 220);
        }
        float sum = 0;
        for (float w : want) {
            sum += w;
        }
        float[] widths = new float[n];
        for (int c = 0; c < n; c++) {
            widths[c] = want[c] * total / sum;
        }
        return widths;
    }

    private static float headerRow(PdfText text, PDPageContentStream content, List<ReportColumn> columns,
                                   float[] widths, float left, float y) throws IOException {
        List<PdfText.Lines> cells = new ArrayList<>();
        for (int c = 0; c < columns.size(); c++) {
            cells.add(text.layout(columns.get(c).header(), widths[c] - CELL_PAD * 2, SIZE, 6.5f, true, 2));
        }
        int lines = cells.stream().mapToInt(l -> Math.max(1, l.lines().size())).max().orElse(1);
        float height = lines * LINE + CELL_PAD * 2;
        float width = 0;
        for (float w : widths) {
            width += w;
        }
        content.setNonStrokingColor(HEADER_FILL);
        content.addRect(left, y - height, width, height);
        content.fill();
        drawRow(text, content, columns, cells, widths, left, y, true);
        y -= height;
        content.setStrokingColor(PdfLetterhead.ACCENT);
        content.setLineWidth(0.8f);
        content.moveTo(left, y);
        content.lineTo(left + width, y);
        content.stroke();
        return y;
    }

    private static List<PdfText.Lines> cells(PdfText text, List<ReportColumn> columns, List<String> row, float[] widths) {
        List<PdfText.Lines> cells = new ArrayList<>();
        for (int c = 0; c < columns.size(); c++) {
            String value = c < row.size() && row.get(c) != null ? cell(columns.get(c), row.get(c)) : "";
            cells.add(text.layout(value, widths[c] - CELL_PAD * 2, SIZE, 6.5f, false, 3));
        }
        return cells;
    }

    private static void drawRow(PdfText text, PDPageContentStream content, List<ReportColumn> columns,
                                List<PdfText.Lines> cells, float[] widths, float left, float y, boolean bold)
            throws IOException {
        float x = left;
        for (int c = 0; c < columns.size(); c++) {
            PdfText.Lines lines = cells.get(c);
            float lineY = y - CELL_PAD - LINE + 2.5f;
            for (String line : lines.lines()) {
                float at = x + CELL_PAD;
                if (columns.get(c).align() == ReportColumn.Align.RIGHT) {
                    at = x + widths[c] - CELL_PAD - text.width(line, lines.size(), bold);
                }
                text.draw(content, line, at, lineY, lines.size(), bold, PdfLetterhead.INK);
                lineY -= LINE;
            }
            x += widths[c];
        }
    }

    private static void rule(PDPageContentStream content, float left, float right, float y) throws IOException {
        content.setStrokingColor(PdfLetterhead.RULE);
        content.setLineWidth(0.4f);
        content.moveTo(left, y);
        content.lineTo(right, y);
        content.stroke();
    }

    private static String cell(ReportColumn column, String value) {
        return column.money() ? rupees(value) : value;
    }

    private static String shown(SummaryItem item) {
        return item.value().matches("-?\\d+\\.\\d{2}") ? rupees(item.value()) : item.value();
    }

    /** "1250.00" as "₹1,250.00", grouped as amounts are written in India; anything else as it came. */
    static String rupees(String value) {
        BigDecimal amount;
        try {
            amount = new BigDecimal(value.strip());
        } catch (NumberFormatException e) {
            return value;
        }
        String sign = amount.signum() < 0 ? "-" : "";
        String plain = amount.abs().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
        String whole = plain.substring(0, plain.indexOf('.'));
        String paise = plain.substring(plain.indexOf('.'));
        if (whole.length() > 3) {
            String last = whole.substring(whole.length() - 3);
            String rest = whole.substring(0, whole.length() - 3);
            StringBuilder grouped = new StringBuilder();
            for (int i = rest.length(); i > 0; i -= 2) {
                grouped.insert(0, rest.substring(Math.max(0, i - 2), i) + (grouped.length() > 0 ? "," : ""));
            }
            whole = grouped + "," + last;
        }
        return sign + "₹" + whole + paise;
    }
}
