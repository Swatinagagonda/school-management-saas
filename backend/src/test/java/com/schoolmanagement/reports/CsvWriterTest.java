package com.schoolmanagement.reports;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CSV escaping and the formula-injection guard.
 *
 * <p>A plain unit test with no Spring context: this is string handling, and
 * the rules are worth asserting directly rather than inferring from the shape
 * of a whole report.
 */
@DisplayName("CSV writing")
class CsvWriterTest {

    @Nested
    @DisplayName("Escaping")
    class Escaping {

        @Test
        @DisplayName("ordinary values are written as-is")
        void plainValuesAreUntouched() {
            assertThat(CsvWriter.escape("Ada Lovelace")).isEqualTo("Ada Lovelace");
            assertThat(CsvWriter.escape("STU-001")).isEqualTo("STU-001");
        }

        @Test
        @DisplayName("null and empty both become an empty field")
        void nullIsEmpty() {
            assertThat(CsvWriter.escape(null)).isEmpty();
            assertThat(CsvWriter.escape("")).isEmpty();
        }

        @Test
        @DisplayName("a comma forces quoting")
        void commaIsQuoted() {
            assertThat(CsvWriter.escape("Khan, Ada")).isEqualTo("\"Khan, Ada\"");
        }

        @Test
        @DisplayName("a quote is doubled inside a quoted field, per RFC 4180")
        void quoteIsDoubled() {
            assertThat(CsvWriter.escape("Ada \"Ace\" Khan"))
                    .isEqualTo("\"Ada \"\"Ace\"\" Khan\"");
        }

        @Test
        @DisplayName("a newline inside a value is quoted rather than breaking the row")
        void newlineIsQuoted() {
            // An address typed with a line break must not become two rows --
            // that would shift every later column by one.
            assertThat(CsvWriter.escape("12 Mall Road\nLahore"))
                    .isEqualTo("\"12 Mall Road\nLahore\"");
        }
    }

    @Nested
    @DisplayName("Formula injection")
    class FormulaInjection {

        @ParameterizedTest
        @ValueSource(strings = {
                "=cmd|' /C calc'!A0",
                "+1+1",
                "@SUM(A1:A9)",
                "-2+3+cmd|' /C calc'!A0"
        })
        @DisplayName("a cell that a spreadsheet would execute is prefixed with an apostrophe")
        void dangerousCellsAreNeutralised(String payload) {
            String escaped = CsvWriter.escape(payload);

            // The apostrophe forces the cell to be read as text. It may then
            // also be quoted, because these payloads contain commas.
            assertThat(escaped.replace("\"", "")).startsWith("'");
        }

        @Test
        @DisplayName("a negative amount is left alone, so money still sums")
        void negativeNumbersAreNotGuarded() {
            // A reversal is a compensating entry, so the collection register
            // genuinely contains negatives. Guarding them would turn the
            // amount column into text.
            assertThat(CsvWriter.escape("-5000.00")).isEqualTo("-5000.00");
            assertThat(CsvWriter.escape("-1")).isEqualTo("-1");
            assertThat(CsvWriter.escape("+250.50")).isEqualTo("+250.50");
        }

        @Test
        @DisplayName("the lone dash these reports use for \"not recorded\" is left alone")
        void loneDashIsNotAFormula() {
            // Found over live HTTP: every unplaced student exported as '- in
            // four columns. A formula needs an operator and an operand, and a
            // spreadsheet already reads a bare dash as text.
            assertThat(CsvWriter.escape("-")).isEqualTo("-");
            assertThat(CsvWriter.escape("=")).isEqualTo("=");
        }

        @Test
        @DisplayName("a dangerous character elsewhere in the value is harmless")
        void onlyTheFirstCharacterMatters() {
            // A formula is only a formula when it starts the cell.
            assertThat(CsvWriter.escape("Grade 5=A")).isEqualTo("Grade 5=A");
        }
    }

    @Nested
    @DisplayName("The document")
    class Document {

        @Test
        @DisplayName("the first row is preceded by a UTF-8 BOM, so Excel reads it as UTF-8")
        void bomIsWrittenOnce() throws IOException {
            byte[] written = write(writer -> {
                writer.row(List.of("Name"));
                writer.row(List.of("Ayesha"));
            });

            assertThat(written).startsWith(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});

            String text = new String(written, StandardCharsets.UTF_8);
            // Once, not per row.
            assertThat(text.chars().filter(c -> c == '\uFEFF').count()).isEqualTo(1);
        }

        @Test
        @DisplayName("nothing at all is written when no row is produced")
        void noRowsMeansNoBytes() throws IOException {
            // Load-bearing: a report validates its parameters before emitting
            // anything, and a BOM flushed on close would commit the response
            // and turn a 422 into a three-byte CSV.
            assertThat(write(writer -> { })).isEmpty();
        }

        @Test
        @DisplayName("rows are terminated CRLF")
        void rowsEndCrLf() throws IOException {
            byte[] written = write(writer -> writer.row(List.of("a", "b")));

            assertThat(new String(written, StandardCharsets.UTF_8))
                    .endsWith("a,b\r\n");
        }
    }

    /** Runs a block against a writer and returns what reached the stream. */
    private byte[] write(WriterBlock block) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (CsvWriter writer = new CsvWriter(out)) {
            block.accept(writer);
        }
        return out.toByteArray();
    }

    @FunctionalInterface
    private interface WriterBlock {
        void accept(CsvWriter writer) throws IOException;
    }
}
