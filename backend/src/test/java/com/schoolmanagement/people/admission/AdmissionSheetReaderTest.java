package com.schoolmanagement.people.admission;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.admission.AdmissionSheetReader.SheetRow;
import com.schoolmanagement.people.admission.TestWorkbooks.Student;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.ReadingOptions;
import org.dhatim.fastexcel.reader.Row;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static com.schoolmanagement.people.admission.AdmissionColumn.DATE_OF_BIRTH;
import static com.schoolmanagement.people.admission.AdmissionColumn.FIRST_NAME;
import static com.schoolmanagement.people.admission.AdmissionColumn.GENDER;
import static com.schoolmanagement.people.admission.AdmissionColumn.PARENT1_PHONE;
import static com.schoolmanagement.people.admission.AdmissionColumn.PARENT1_RELATIONSHIP;
import static com.schoolmanagement.people.admission.AdmissionColumn.ROLL_NUMBER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Reading a bulk admission file (STEP 2B-b): cells, columns and the file itself. */
@DisplayName("Bulk admission file reader")
class AdmissionSheetReaderTest {

    private static final LocalDate BORN = LocalDate.of(2015, 6, 15);

    private static SheetRow only(Student student) {
        return AdmissionSheetReader.read(TestWorkbooks.students(List.of(student))).rows().getFirst();
    }

    @Nested
    @DisplayName("Phone numbers")
    class Phones {

        private String phone(Object cell) {
            SheetRow row = only(Student.of("Asha", "Rao", BORN, "Lata", null).set(PARENT1_PHONE, cell));
            assertThat(row.problems()).doesNotContainKey(PARENT1_PHONE);
            return row.get(PARENT1_PHONE);
        }

        private String problem(Object cell) {
            return only(Student.of("Asha", "Rao", BORN, "Lata", null).set(PARENT1_PHONE, cell)).problems().get(PARENT1_PHONE);
        }

        @Test
        @DisplayName("typed as an Excel number: the exact digits, never 9.845012345E9 or 9845012345.0")
        void excelNumbers() {
            assertThat(phone(9845012345L)).isEqualTo("9845012345");
            assertThat(phone(new BigDecimal("9.845012345E9"))).isEqualTo("9845012345");
            assertThat(phone(9845012345.0)).isEqualTo("9845012345");
        }

        @Test
        @DisplayName("+91 typed as a number (919845012345) is +91; a landline that lost its leading 0 gets it back")
        void countryCodeAndLeadingZero() {
            assertThat(phone(919845012345L)).isEqualTo("+91 9845012345");
            // 022 1234 5678 (Mumbai) as a number: no mobile starts with 2, so the 0 is restored.
            assertThat(phone(2212345678L)).isEqualTo("02212345678");
            assertThat(phone(1123456789L)).isEqualTo("01123456789");
            // Starting 6 to 9 it may be a mobile number, and is read as one.
            assertThat(phone(7012345678L)).isEqualTo("7012345678");
            assertThat(phone(8012345678L)).isEqualTo("8012345678");
        }

        @Test
        @DisplayName("typed as text: kept as typed, a leading 0 and +91 included; .0 from a conversion dropped")
        void text() {
            assertThat(phone("09845012345")).isEqualTo("09845012345");
            assertThat(phone("+91 98450 12345")).isEqualTo("+91 98450 12345");
            assertThat(phone("98450-12345")).isEqualTo("98450-12345");
            assertThat(phone("9845012345.0")).isEqualTo("9845012345");
            assertThat(phone("919845012345")).isEqualTo("+91 9845012345");
        }

        @Test
        @DisplayName("text Excel already shortened to 9.84501E+09 is refused: digits may be lost")
        void shortenedText() {
            assertThat(problem("9.84501E+09")).contains("digits may be lost");
            assertThat(problem(new BigDecimal("98450.5"))).contains("is not a phone number");
        }
    }

    @Nested
    @DisplayName("Gender, relationship and dates")
    class Choices {

        @Test
        @DisplayName("gender: M, F, Male, Female, Other in any case")
        void gender() {
            for (var typed : List.of("M", "m", "male", "MALE", " Male ")) {
                assertThat(only(Student.of("A", "B", BORN, "C", "9845012345").set(GENDER, typed)).get(GENDER))
                        .as(typed).isEqualTo("MALE");
            }
            for (var typed : List.of("F", "f", "female", "FEMALE")) {
                assertThat(only(Student.of("A", "B", BORN, "C", "9845012345").set(GENDER, typed)).get(GENDER))
                        .as(typed).isEqualTo("FEMALE");
            }
            assertThat(only(Student.of("A", "B", BORN, "C", "9845012345").set(GENDER, "other")).get(GENDER)).isEqualTo("OTHER");
            assertThat(only(Student.of("A", "B", BORN, "C", "9845012345").set(GENDER, "X")).problems().get(GENDER))
                    .contains("Male, Female or Other");
        }

        @Test
        @DisplayName("relationship: the six, in any case, and grandfather, sister and so on")
        void relationship() {
            assertThat(only(Student.of("A", "B", BORN, "C", "9845012345").set(PARENT1_RELATIONSHIP, "FATHER"))
                    .get(PARENT1_RELATIONSHIP)).isEqualTo("FATHER");
            assertThat(only(Student.of("A", "B", BORN, "C", "9845012345").set(PARENT1_RELATIONSHIP, "Grandmother"))
                    .get(PARENT1_RELATIONSHIP)).isEqualTo("GRANDPARENT");
            assertThat(only(Student.of("A", "B", BORN, "C", "9845012345").set(PARENT1_RELATIONSHIP, "Uncle"))
                    .problems().get(PARENT1_RELATIONSHIP)).contains("is not a relationship");
        }

        @Test
        @DisplayName("dates: an Excel date, or DD-MM-YYYY, DD/MM/YYYY, DD.MM.YYYY and YYYY-MM-DD as text; never month first")
        void dates() {
            for (Object typed : List.<Object>of(BORN, "15-06-2015", "15/6/2015", "15.06.2015", "2015-06-15")) {
                assertThat(only(Student.of("A", "B", null, "C", "9845012345").set(DATE_OF_BIRTH, typed)).get(DATE_OF_BIRTH))
                        .as(typed.toString()).isEqualTo("2015-06-15");
            }
            // 03/04/2015 is 3 April, as an Indian school writes it.
            assertThat(only(Student.of("A", "B", null, "C", "9845012345").set(DATE_OF_BIRTH, "03/04/2015")).get(DATE_OF_BIRTH))
                    .isEqualTo("2015-04-03");
            for (Object wrong : List.<Object>of("06/15/2015", "31-02-2015", "15-06-15", "June 2015", 2015)) {
                assertThat(only(Student.of("A", "B", null, "C", "9845012345").set(DATE_OF_BIRTH, wrong)).problems())
                        .as(wrong.toString()).containsKey(DATE_OF_BIRTH);
            }
        }

        @Test
        @DisplayName("a roll number typed as a number is 12, not 12.0")
        void rollNumber() {
            assertThat(only(Student.of("A", "B", BORN, "C", "9845012345").set(ROLL_NUMBER, 12)).get(ROLL_NUMBER)).isEqualTo("12");
        }

        @Test
        @DisplayName("a formula is not calculated: the value Excel saved with it is read")
        void formula() {
            String header = TestWorkbooks.text("A1", "First name") + TestWorkbooks.text("B1", "Last name")
                    + TestWorkbooks.text("C1", "Gender") + TestWorkbooks.text("D1", "Date of birth")
                    + TestWorkbooks.text("E1", "Parent 1 relationship") + TestWorkbooks.text("F1", "Parent 1 first name")
                    + TestWorkbooks.text("G1", "Parent 1 last name") + TestWorkbooks.text("H1", "Parent 1 phone");
            String row = TestWorkbooks.text("A2", "Asha") + "<c r=\"B2\" t=\"str\"><f>UPPER(\"rao\")</f><v>RAO</v></c>"
                    + TestWorkbooks.text("C2", "F") + TestWorkbooks.number("D2", new BigDecimal("42170"))
                    + TestWorkbooks.text("E2", "Mother") + TestWorkbooks.text("F2", "Lata")
                    + TestWorkbooks.text("G2", "Rao") + "<c r=\"H2\"><f>9845012340+5</f><v>9845012345</v></c>";
            SheetRow read = AdmissionSheetReader.read(TestWorkbooks.handMade(
                    "<row r=\"1\">" + header + "</row><row r=\"2\">" + row + "</row>")).rows().getFirst();
            assertThat(read.get(AdmissionColumn.LAST_NAME)).isEqualTo("RAO");
            assertThat(read.get(PARENT1_PHONE)).isEqualTo("9845012345");
            assertThat(read.get(DATE_OF_BIRTH)).isEqualTo("2015-06-15");
        }
    }

    @Nested
    @DisplayName("Columns and rows")
    class Layout {

        @Test
        @DisplayName("columns in any order, headers in any case with a * or not, under a title row; others ignored")
        void anyOrder() {
            byte[] file = TestWorkbooks.sheet(List.of(
                    List.of("Admissions, Grade 5 A"),
                    List.of("PARENT 1 PHONE *", "dob", "Gender", "last name", "first name", "Parent 1 Relationship",
                            "Parent 1 first name", "Parent 1 last name", "Fees paid"),
                    List.of("98450 12345", "15-06-2015", "F", "Rao", "Asha", "Mother", "Lata", "Rao", "Yes")));
            var sheet = AdmissionSheetReader.read(file);
            assertThat(sheet.ignoredHeaders()).containsExactly("Fees paid");
            SheetRow row = sheet.rows().getFirst();
            assertThat(row.rowNumber()).isEqualTo(3);
            assertThat(row.get(FIRST_NAME)).isEqualTo("Asha");
            assertThat(row.get(DATE_OF_BIRTH)).isEqualTo("2015-06-15");
            assertThat(row.problems()).isEmpty();
        }

        @Test
        @DisplayName("blank rows are skipped, and the row numbers are Excel's")
        void blankRows() {
            List<List<Object>> rows = new ArrayList<>();
            rows.add(new ArrayList<>(TestWorkbooks.HEADERS));
            rows.add(Student.of("Asha", "Rao", BORN, "Lata", "9845012345").cells());
            rows.add(List.of("", " "));
            rows.add(Student.of("Ravi", "Rao", BORN, "Lata", "9845012345").cells());
            assertThat(AdmissionSheetReader.read(TestWorkbooks.sheet(rows)).rows())
                    .extracting(SheetRow::rowNumber).containsExactly(2, 4);
        }

        @Test
        @DisplayName("a required column missing, a column twice, or no header row: refused, saying which")
        void headers() {
            assertThatThrownBy(() -> AdmissionSheetReader.read(TestWorkbooks.sheet(List.of(
                    List.of("First name", "Last name", "Gender", "Date of birth")))))
                    .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Parent 1 phone");
            List<Object> twice = new ArrayList<>(TestWorkbooks.HEADERS);
            twice.add("Gender");
            assertThatThrownBy(() -> AdmissionSheetReader.read(TestWorkbooks.sheet(List.of(twice))))
                    .hasMessageContaining("appear twice: Gender");
            assertThatThrownBy(() -> AdmissionSheetReader.read(TestWorkbooks.sheet(List.of(List.of("Name", "Class")))))
                    .hasMessageContaining("No header row");
        }

        @Test
        @DisplayName("500 students is the most; 501 is refused")
        void rowLimit() {
            List<Student> five100 = IntStream.range(0, 500).mapToObj(i -> Student.of("C" + i, "R", BORN, "P", "98450" + (10000 + i))).toList();
            assertThat(AdmissionSheetReader.read(TestWorkbooks.students(five100)).rows()).hasSize(500);
            List<Student> more = new ArrayList<>(five100);
            more.add(Student.of("One", "More", BORN, "P", "9845099999"));
            assertThatThrownBy(() -> AdmissionSheetReader.read(TestWorkbooks.students(more)))
                    .hasMessageContaining("more than 500 students");
        }
    }

    @Nested
    @DisplayName("The file")
    class Files {

        @Test
        @DisplayName("not an .xlsx: a CSV, an old .xls or password-protected file, an empty file, a damaged one")
        void notXlsx() {
            assertThatThrownBy(() -> AdmissionSheetReader.read("First name,Last name\nAsha,Rao".getBytes(StandardCharsets.UTF_8)))
                    .hasMessageContaining("not an Excel .xlsx file");
            byte[] ole2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1, 0, 0};
            assertThatThrownBy(() -> AdmissionSheetReader.read(ole2)).hasMessageContaining("older .xls file or a password-protected");
            assertThatThrownBy(() -> AdmissionSheetReader.read(new byte[0])).hasMessageContaining("empty");
            byte[] damaged = TestWorkbooks.students(List.of());
            byte[] cut = java.util.Arrays.copyOf(damaged, damaged.length / 2);
            assertThatThrownBy(() -> AdmissionSheetReader.read(cut)).isInstanceOf(BusinessRuleException.class);
        }

        @Test
        @DisplayName("larger than 2 MB, or a small file that unpacks to far more (a compressed-file bomb): refused")
        void tooBig() {
            assertThatThrownBy(() -> AdmissionSheetReader.read(new byte[AdmissionSheetReader.MAX_BYTES + 1]))
                    .hasMessageContaining("larger than 2 MB");
            byte[] bomb = TestWorkbooks.bomb(64);
            assertThat(bomb.length).isLessThan(AdmissionSheetReader.MAX_BYTES);
            assertThatThrownBy(() -> AdmissionSheetReader.read(bomb)).hasMessageContaining("far more than a class list");
        }
    }

    @Nested
    @DisplayName("The sample file")
    class Sample {

        @Test
        @DisplayName("reads back as the reader expects: every column, the example row, phone columns as text")
        void readsBack() throws IOException {
            byte[] sample = AdmissionSample.build();
            var sheet = AdmissionSheetReader.read(sample);
            assertThat(sheet.ignoredHeaders()).isEmpty();
            SheetRow example = sheet.rows().getFirst();
            assertThat(sheet.rows()).hasSize(1);
            assertThat(example.problems()).isEmpty();
            assertThat(example.get(DATE_OF_BIRTH)).isEqualTo("2015-06-15");
            assertThat(example.get(PARENT1_PHONE)).isEqualTo("98450 12345");
            assertThat(example.get(AdmissionColumn.PARENT2_PHONE)).isEqualTo("+91 98450 67890");

            try (ReadableWorkbook workbook = new ReadableWorkbook(new ByteArrayInputStream(sample), new ReadingOptions(true, false))) {
                List<Row> rows = workbook.getFirstSheet().read();
                Row header = rows.getFirst();
                assertThat(header.getCellText(FIRST_NAME.ordinal())).isEqualTo("First name *");
                assertThat(header.getCellText(ROLL_NUMBER.ordinal())).isEqualTo("Roll no.");
                assertThat(workbook.getSheets().map(s -> s.getName()).toList()).containsExactly("Students", "Instructions");
            }
        }

        @Test
        @DisplayName("every phone column and the roll no. column is text all the way down, so Excel keeps a 0 or +91 typed later")
        void textColumns() throws IOException {
            String sheet = part(AdmissionSample.build(), "xl/worksheets/sheet1.xml");
            String styles = part(AdmissionSample.build(), "xl/styles.xml");
            java.util.Set<Integer> text = new java.util.TreeSet<>();
            var cols = java.util.regex.Pattern.compile("<col min=\"(\\d+)\"[^>]*style=\"(\\d+)\"").matcher(sheet);
            List<String> xfs = java.util.regex.Pattern.compile("<xf [^>]*numFmtId=\"(\\d+)\"").matcher(
                    styles.substring(styles.indexOf("<cellXfs"))).results().map(m -> m.group(1)).toList();
            var textFormat = java.util.regex.Pattern.compile("numFmtId=\"(\\d+)\" formatCode=\"@\"").matcher(styles);
            assertThat(textFormat.find()).isTrue();
            while (cols.find()) {
                if (xfs.get(Integer.parseInt(cols.group(2))).equals(textFormat.group(1))) {
                    text.add(Integer.parseInt(cols.group(1)) - 1);
                }
            }
            assertThat(text).containsExactlyInAnyOrder(ROLL_NUMBER.ordinal(), AdmissionColumn.PHONE.ordinal(),
                    PARENT1_PHONE.ordinal(), AdmissionColumn.PARENT2_PHONE.ordinal());
            assertThat(sheet).contains("<formula1>\"Male,Female,Other\"</formula1>");
        }

        private static String part(byte[] xlsx, String name) throws IOException {
            try (var zip = org.apache.commons.compress.archivers.zip.ZipFile.builder()
                    .setSeekableByteChannel(new org.apache.commons.compress.utils.SeekableInMemoryByteChannel(xlsx)).get()) {
                var entry = zip.getEntry(name);
                if (entry == null) {
                    throw new AssertionError(name + " not in the file");
                }
                try (var in = zip.getInputStream(entry)) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
    }
}
