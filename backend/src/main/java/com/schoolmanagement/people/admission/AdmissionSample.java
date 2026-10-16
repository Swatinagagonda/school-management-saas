package com.schoolmanagement.people.admission;

import org.dhatim.fastexcel.DataValidationErrorStyle;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;

/**
 * The sample bulk admission file (STEP 2B-b): a Students sheet with the
 * headers and one example row, and an Instructions sheet.
 *
 * <p>Built from {@link AdmissionColumn}, as the reader is. Phone and roll
 * number columns are formatted as text, so Excel keeps what is typed: a
 * leading 0, a +91, and no 9.85E+09.
 */
public final class AdmissionSample {

    public static final String FILE_NAME = "bulk-admission-sample.xlsx";
    private static final String TEXT_FORMAT = "@";

    private AdmissionSample() {
    }

    public static byte[] build() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            Workbook workbook = new Workbook(out, "School Management", "1.0");
            students(workbook.newWorksheet("Students"));
            instructions(workbook.newWorksheet("Instructions"));
            workbook.finish();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        return out.toByteArray();
    }

    private static void students(Worksheet sheet) {
        AdmissionColumn[] columns = AdmissionColumn.values();
        int lastRow = AdmissionSheetReader.MAX_ROWS;
        for (int c = 0; c < columns.length; c++) {
            AdmissionColumn column = columns[c];
            if (column.kind() == AdmissionColumn.Kind.PHONE || column == AdmissionColumn.ROLL_NUMBER) {
                sheet.style(c).format(TEXT_FORMAT).set();
            }
            sheet.value(0, c, column.header() + (column.required() ? " *" : ""));
            sheet.style(0, c).bold().fillColor("E8EEF7").wrapText(true).set();
            sheet.width(c, Math.max(14, column.header().length() + 4));

            if (column == AdmissionColumn.DATE_OF_BIRTH) {
                sheet.value(1, c, LocalDate.of(2015, 6, 15));
                sheet.style(1, c).format("dd-mm-yyyy").set();
            } else if (!column.example().isEmpty()) {
                sheet.value(1, c, column.example());
                if (column.kind() == AdmissionColumn.Kind.PHONE || column == AdmissionColumn.ROLL_NUMBER) {
                    sheet.style(1, c).format(TEXT_FORMAT).set();
                }
            }
            switch (column.kind()) {
                case GENDER -> dropdown(sheet, c, lastRow, "Male,Female,Other");
                case RELATIONSHIP -> dropdown(sheet, c, lastRow, "Father,Mother,Guardian,Grandparent,Sibling,Other");
                default -> {
                }
            }
        }
        sheet.freezePane(0, 1);
    }

    /** A list to pick from, which still lets M or F be typed (an information, not a stop). */
    private static void dropdown(Worksheet sheet, int column, int lastRow, String choices) {
        sheet.range(1, column, lastRow, column).validateWithListByFormula("\"" + choices + "\"")
                .allowBlank(true).showDropdown(true).errorStyle(DataValidationErrorStyle.INFORMATION)
                .errorTitle("Choose from the list").error("Choose from the list. M or F also work for gender.");
    }

    private static void instructions(Worksheet sheet) {
        List<String> lines = List.of(
                "How to fill in this file",
                "",
                "1. One row per student, starting under the example row. Delete the example row (Asha Rao) before uploading.",
                "2. One file is for one class and section: you choose them on the screen when you upload.",
                "3. Columns marked * are needed. Leave a column empty if you do not know it; do not delete the column.",
                "4. Dates as DD-MM-YYYY, for example 15-06-2015, with the year in full.",
                "5. Gender: Male, Female or Other (M or F also work).",
                "6. Relationship: Father, Mother, Guardian, Grandparent, Sibling or Other.",
                "7. Phone numbers: 98450 12345, 09845012345 or +91 98450 12345. The phone columns are text, so Excel keeps them as typed.",
                "8. Brothers and sisters: give the same parent phone number on each child's row; the parent is created once.",
                "9. A parent already on file with that phone number is shown in the preview, where you choose whether it is the same person.",
                "10. Upload the file to see a preview. Nothing is saved until every problem is fixed and you press Import.",
                "",
                "Up to " + AdmissionSheetReader.MAX_ROWS + " students and 2 MB per file. Admission numbers are given by the school's own sequence.",
                "",
                "Column", "");
        int row = 0;
        for (String line : lines) {
            if (!line.isEmpty()) {
                sheet.value(row, 0, line);
            }
            row++;
        }
        sheet.style(0, 0).bold().set();
        int header = row - 2;
        sheet.value(header, 1, "Needed");
        sheet.value(header, 2, "Example");
        sheet.range(header, 0, header, 2).style().bold().set();
        row = header + 1;
        for (AdmissionColumn column : AdmissionColumn.values()) {
            sheet.value(row, 0, column.header());
            sheet.value(row, 1, column.required() ? "Yes"
                    : AdmissionColumn.PARENT2_NEEDED.contains(column) ? "If any Parent 2 column is filled" : "No");
            sheet.value(row, 2, column == AdmissionColumn.DATE_OF_BIRTH ? "15-06-2015" : column.example());
            row++;
        }
        sheet.width(0, 60);
        sheet.width(1, 30);
        sheet.width(2, 20);
    }
}
