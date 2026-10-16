package com.schoolmanagement.people.admission;

import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Excel files for the bulk admission tests, made as Excel would save them. */
final class TestWorkbooks {

    /** The headers of the sample file, in its order. */
    static final List<String> HEADERS = Arrays.stream(AdmissionColumn.values()).map(AdmissionColumn::header).toList();

    private TestWorkbooks() {
    }

    /** One sheet; each value a String, Number or LocalDate (written as an Excel date). Null is an empty cell. */
    static byte[] sheet(List<List<Object>> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            Workbook workbook = new Workbook(out, "Test", "1.0");
            Worksheet sheet = workbook.newWorksheet("Students");
            for (int r = 0; r < rows.size(); r++) {
                List<Object> row = rows.get(r);
                for (int c = 0; c < row.size(); c++) {
                    Object value = row.get(c);
                    switch (value) {
                        case null -> {
                        }
                        case String text -> sheet.value(r, c, text);
                        case Number number -> sheet.value(r, c, number);
                        case LocalDate date -> {
                            sheet.value(r, c, date);
                            sheet.style(r, c).format("dd-mm-yyyy").set();
                        }
                        default -> throw new IllegalArgumentException(value.toString());
                    }
                }
            }
            workbook.finish();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return out.toByteArray();
    }

    /** The sample's headers, then these students. */
    static byte[] students(List<Student> students) {
        List<List<Object>> rows = new ArrayList<>();
        rows.add(new ArrayList<>(HEADERS));
        students.forEach(s -> rows.add(s.cells()));
        return sheet(rows);
    }

    /** A student row by column; anything not set is empty. */
    static final class Student {
        private final Object[] cells = new Object[AdmissionColumn.values().length];

        static Student of(String first, String last, LocalDate born, String parentFirst, Object parentPhone) {
            return new Student().set(AdmissionColumn.FIRST_NAME, first).set(AdmissionColumn.LAST_NAME, last)
                    .set(AdmissionColumn.GENDER, "F").set(AdmissionColumn.DATE_OF_BIRTH, born)
                    .set(AdmissionColumn.PARENT1_RELATIONSHIP, "Mother").set(AdmissionColumn.PARENT1_FIRST_NAME, parentFirst)
                    .set(AdmissionColumn.PARENT1_LAST_NAME, last).set(AdmissionColumn.PARENT1_PHONE, parentPhone);
        }

        Student set(AdmissionColumn column, Object value) {
            cells[column.ordinal()] = value;
            return this;
        }

        List<Object> cells() {
            return new ArrayList<>(Arrays.asList(cells));
        }
    }

    /**
     * A workbook written by hand, for what the writer cannot make: a formula
     * with the value Excel saved for it. {@code cellsXml} is the inside of
     * {@code <sheetData>}.
     */
    static byte[] handMade(String cellsXml) {
        return zip(List.of(
                new Part("[Content_Types].xml", """
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                        <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                        <Default Extension="xml" ContentType="application/xml"/>
                        <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                        <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                        </Types>"""),
                new Part("_rels/.rels", """
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                        </Relationships>"""),
                new Part("xl/workbook.xml", """
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                        <sheets><sheet name="Students" sheetId="1" r:id="rId1"/></sheets>
                        </workbook>"""),
                new Part("xl/_rels/workbook.xml.rels", """
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                        <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                        </Relationships>"""),
                new Part("xl/worksheets/sheet1.xml", """
                        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                        <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>%s</sheetData></worksheet>"""
                        .formatted(cellsXml))));
    }

    /** A zip that is small but unpacks to {@code megabytes} of zeros. */
    static byte[] bomb(int megabytes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            byte[] zeros = new byte[1024 * 1024];
            for (int i = 0; i < megabytes; i++) {
                zip.write(zeros);
            }
            zip.closeEntry();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return out.toByteArray();
    }

    /** An inline-string cell for {@link #handMade}. */
    static String text(String ref, String value) {
        return "<c r=\"%s\" t=\"inlineStr\"><is><t>%s</t></is></c>".formatted(ref, value);
    }

    static String number(String ref, BigDecimal value) {
        return "<c r=\"%s\"><v>%s</v></c>".formatted(ref, value.toPlainString());
    }

    private record Part(String name, String content) {
    }

    private static byte[] zip(List<Part> parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Part part : parts) {
                zip.putNextEntry(new ZipEntry(part.name()));
                zip.write(part.content().strip().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return out.toByteArray();
    }
}
