package com.schoolmanagement.reports;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Writes RFC 4180 CSV straight to the response, a row at a time.
 *
 * <p>Deliberately not a dependency. The format is small enough to implement
 * correctly, and the two things that actually matter here -- formula injection
 * and the byte order mark -- are decisions a library would make for us, not
 * always the way this project needs them.
 *
 * <h2>Formula injection</h2>
 *
 * <p>A cell beginning {@code =}, {@code +}, {@code -}, {@code @}, tab or
 * carriage return is executed as a formula when the file is opened in Excel or
 * Sheets. Student names, guardian names and expense categories are all free
 * text typed by a user, so a student registered as
 * {@code =cmd|' /C calc'!A0} becomes code the moment an administrator opens
 * the export. Prefixing the cell with an apostrophe forces it to be read as
 * text; the apostrophe is not part of the value and the spreadsheet does not
 * display it.
 *
 * <p><strong>Numbers are exempt.</strong> A blanket guard on {@code -} would
 * quote every negative amount -- and this system has them, because a reversal
 * is a compensating entry -- turning a column of money into a column of text
 * that will not sum. So the guard applies only when the cell starts with a
 * dangerous character AND is not a plain number.
 *
 * <h2>The byte order mark</h2>
 *
 * <p>Excel reads a BOM-less file as the system code page, so a name in Urdu or
 * Arabic script arrives as mojibake in the market this product is built for.
 * Three bytes fix it, and every other consumer tolerates them.
 *
 * <p>It is written lazily, on the first row rather than in the constructor.
 * A report validates its parameters before it emits anything, so a bad date
 * must leave the response untouched -- and a BOM sitting in the buffer would
 * be flushed by {@code close()} on the way out, committing the response and
 * turning the 422 the caller should have received into a CSV containing three
 * bytes and nothing else.
 */
final class CsvWriter implements AutoCloseable {

    /** UTF-8 BOM: what tells Excel this file is not the local code page. */
    private static final String BOM = "\uFEFF";

    /** Characters a spreadsheet treats as the start of a formula. */
    private static final String DANGEROUS_PREFIXES = "=+-@\t\r";

    /** A plain number, which is safe to leave unguarded even if it starts with a sign. */
    private static final Pattern NUMERIC = Pattern.compile("^[+-]?\\d+(\\.\\d+)?$");

    private final Writer out;
    private boolean started;

    CsvWriter(OutputStream stream) {
        this.out = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8));
    }

    /** Writes one row, terminated CRLF as the RFC specifies. */
    void row(List<String> cells) throws IOException {
        if (!started) {
            out.write(BOM);
            started = true;
        }
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                out.write(',');
            }
            out.write(escape(cells.get(i)));
        }
        out.write("\r\n");
    }

    /** Pushes buffered rows to the client without ending the document. */
    void flush() throws IOException {
        out.flush();
    }

    @Override
    public void close() throws IOException {
        out.flush();
    }

    /**
     * Quotes and neutralises one cell.
     *
     * <p>Visible for testing: the escaping rules are the part of this class
     * worth asserting directly rather than through a whole report.
     */
    static String escape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }

        String cell = guardFormula(value);

        boolean mustQuote = cell.indexOf(',') >= 0
                || cell.indexOf('"') >= 0
                || cell.indexOf('\n') >= 0
                || cell.indexOf('\r') >= 0;

        if (!mustQuote) {
            return cell;
        }
        // RFC 4180: a quote inside a quoted field is written twice.
        return '"' + cell.replace("\"", "\"\"") + '"';
    }

    private static String guardFormula(String value) {
        char first = value.charAt(0);

        if (DANGEROUS_PREFIXES.indexOf(first) < 0) {
            return value;
        }
        // A formula needs an operator AND an operand. A cell holding only "-"
        // is the placeholder these reports print for "not recorded", and a
        // spreadsheet reads it as text already -- guarding it would put a
        // stray apostrophe in every empty cell of every export.
        if (value.length() == 1) {
            return value;
        }
        if (NUMERIC.matcher(value).matches()) {
            return value;
        }
        return "'" + value;
    }
}
