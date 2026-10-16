package com.schoolmanagement.people.admission;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.student.Gender;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.dhatim.fastexcel.reader.Cell;
import org.dhatim.fastexcel.reader.CellType;
import org.dhatim.fastexcel.reader.ExcelReaderException;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads a bulk admission file (STEP 2B-b): the first sheet of an .xlsx, its
 * header row, and one {@link SheetRow} per student.
 *
 * <p>Only reads and converts; whether a row may be admitted is decided by
 * {@link BulkAdmissionService}. A file that cannot be read at all -- too big,
 * not an .xlsx, a compressed-file bomb, too many rows, a required column
 * missing -- is refused with a {@link BusinessRuleException} saying why.
 *
 * <p>Formulas are never calculated: a formula cell is read as the value Excel
 * saved with it. XML DTDs and external entities are off in the library.
 */
public final class AdmissionSheetReader {

    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final int MAX_ROWS = 500;
    /** Unpacked, the parts of a 2 MB workbook are far below this; a bomb is far above. */
    static final long MAX_UNPACKED_BYTES = 30L * 1024 * 1024;
    static final int MAX_PARTS = 200;
    /** The header may sit under a title or two. */
    private static final int HEADER_SEARCH_ROWS = 5;
    private static final int MAX_COLUMNS = 100;

    private static final Pattern DIGITS = Pattern.compile("\\d+");
    private static final Pattern SCIENTIFIC = Pattern.compile("[0-9.]+[eE][+-]?\\d+");
    private static final Pattern WHOLE_WITH_POINT_ZERO = Pattern.compile("(\\d+)\\.0+");
    /** Day first, as Indian schools write dates; never month first, so 03/04 is 3 April. */
    private static final List<DateTimeFormatter> DATE_FORMATS = Stream.of("d-M-uuuu", "d/M/uuuu", "d.M.uuuu", "uuuu-M-d")
            .map(p -> DateTimeFormatter.ofPattern(p, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT))
            .toList();
    private static final LocalDate EXCEL_EPOCH = LocalDate.of(1899, 12, 30);
    private static final LocalDate EXCEL_EPOCH_1904 = LocalDate.of(1904, 1, 1);

    /** One student's row: what was read, by column, and what could not be. */
    public record SheetRow(int rowNumber, Map<AdmissionColumn, String> values, Map<AdmissionColumn, String> problems) {

        public String get(AdmissionColumn column) {
            return values.get(column);
        }
    }

    /** The rows, and the headers in the file that are not ours (they are ignored). */
    public record Sheet(List<SheetRow> rows, List<String> ignoredHeaders) {
    }

    private AdmissionSheetReader() {
    }

    public static Sheet read(byte[] file) {
        checkContainer(file);
        try (ReadableWorkbook workbook = new ReadableWorkbook(new ByteArrayInputStream(file))) {
            boolean date1904 = workbook.isDate1904();
            List<Row> rows;
            try (Stream<Row> stream = workbook.getFirstSheet().openStream()) {
                // Bounded: a sheet of empty rows still counts against the limit below.
                rows = stream.limit(MAX_ROWS + HEADER_SEARCH_ROWS + 1000L).toList();
            }
            return interpret(rows, date1904);
        } catch (IOException | ExcelReaderException | IllegalStateException exception) {
            throw new BusinessRuleException("This file could not be read as an Excel workbook. Save it as .xlsx and try again.");
        }
    }

    // ------------------------------------------------------------ the file

    /** An .xlsx is a zip: refuse anything else, and anything that unpacks to far more than it should. */
    static void checkContainer(byte[] file) {
        if (file == null || file.length == 0) {
            throw new BusinessRuleException("The file is empty.");
        }
        if (file.length > MAX_BYTES) {
            throw new BusinessRuleException("The file is larger than 2 MB. Split it into smaller files, a section at a time.");
        }
        byte[] head = java.util.Arrays.copyOf(file, Math.min(file.length, 8));
        if (ReadableWorkbook.isOLE2Header(head)) {
            throw new BusinessRuleException(
                    "This is an older .xls file or a password-protected workbook. Remove any password and save it as .xlsx.");
        }
        if (!ReadableWorkbook.isOOXMLZipHeader(head)) {
            throw new BusinessRuleException("This is not an Excel .xlsx file. Use the sample file, or save yours as .xlsx.");
        }
        // Count what actually unpacks, not what the entries claim. Read through
        // the zip's directory, as Excel does: java.util.zip's stream reader
        // refuses stored parts written with a trailing size, which is legal.
        long unpacked = 0;
        int parts = 0;
        byte[] buffer = new byte[8192];
        try (ZipFile zip = ZipFile.builder().setSeekableByteChannel(new SeekableInMemoryByteChannel(file)).get()) {
            for (ZipArchiveEntry entry : java.util.Collections.list(zip.getEntriesInPhysicalOrder())) {
                if (++parts > MAX_PARTS) {
                    throw tooLarge();
                }
                if (entry.isDirectory()) {
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    int n;
                    while ((n = in.read(buffer)) > 0) {
                        unpacked += n;
                        if (unpacked > MAX_UNPACKED_BYTES) {
                            throw tooLarge();
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof BusinessRuleException refused) {
                throw refused;
            }
            throw new BusinessRuleException("This file is damaged and could not be opened. Save it again as .xlsx.");
        }
        if (parts == 0) {
            throw new BusinessRuleException("This is not an Excel .xlsx file. Use the sample file, or save yours as .xlsx.");
        }
    }

    private static BusinessRuleException tooLarge() {
        return new BusinessRuleException("This file holds far more than a class list. Use the sample file, a section at a time.");
    }

    // ------------------------------------------------------------- the sheet

    private static Sheet interpret(List<Row> rows, boolean date1904) {
        int headerIndex = -1;
        for (int i = 0; i < Math.min(rows.size(), HEADER_SEARCH_ROWS); i++) {
            if (columnsOf(rows.get(i)).containsValue(AdmissionColumn.FIRST_NAME)) {
                headerIndex = i;
                break;
            }
        }
        if (headerIndex < 0) {
            throw new BusinessRuleException(
                    "No header row was found. The first row must hold the column names, as in the sample file.");
        }
        Row header = rows.get(headerIndex);
        Map<Integer, AdmissionColumn> columns = columnsOf(header);

        List<String> duplicated = columns.values().stream().distinct()
                .filter(c -> columns.values().stream().filter(c::equals).count() > 1)
                .map(AdmissionColumn::header).toList();
        if (!duplicated.isEmpty()) {
            throw new BusinessRuleException("These columns appear twice: %s. Keep one of each."
                    .formatted(String.join(", ", duplicated)));
        }
        List<String> missing = Stream.of(AdmissionColumn.values())
                .filter(c -> c.required() && !columns.containsValue(c)).map(AdmissionColumn::header).toList();
        if (!missing.isEmpty()) {
            throw new BusinessRuleException("These required columns are missing: %s. Use the sample file's headers."
                    .formatted(String.join(", ", missing)));
        }
        List<String> ignored = new ArrayList<>();
        for (Cell cell : header) {
            if (cell != null && cell.getColumnIndex() < MAX_COLUMNS && !columns.containsKey(cell.getColumnIndex())) {
                String text = plain(cell);
                if (text != null) {
                    ignored.add(text);
                }
            }
        }

        List<SheetRow> students = new ArrayList<>();
        for (Row row : rows.subList(headerIndex + 1, rows.size())) {
            Map<AdmissionColumn, String> values = new EnumMap<>(AdmissionColumn.class);
            Map<AdmissionColumn, String> problems = new EnumMap<>(AdmissionColumn.class);
            for (Map.Entry<Integer, AdmissionColumn> column : columns.entrySet()) {
                Cell cell = row.hasCell(column.getKey()) ? row.getCell(column.getKey()) : null;
                read(cell, column.getValue(), date1904, values, problems);
            }
            if (values.isEmpty() && problems.isEmpty()) {
                continue; // a blank row
            }
            if (students.size() == MAX_ROWS) {
                throw new BusinessRuleException("The file has more than %d students. Split it, a section at a time."
                        .formatted(MAX_ROWS));
            }
            students.add(new SheetRow(row.getRowNum(), values, problems));
        }
        if (rows.size() >= MAX_ROWS + HEADER_SEARCH_ROWS + 1000) {
            throw new BusinessRuleException("The file has more than %d rows. Split it, a section at a time."
                    .formatted(MAX_ROWS));
        }
        return new Sheet(students, ignored);
    }

    private static Map<Integer, AdmissionColumn> columnsOf(Row row) {
        Map<Integer, AdmissionColumn> columns = new LinkedHashMap<>();
        for (Cell cell : row) {
            if (cell == null || cell.getColumnIndex() >= MAX_COLUMNS) {
                continue;
            }
            String text = plain(cell);
            for (AdmissionColumn column : AdmissionColumn.values()) {
                if (column.matches(text)) {
                    columns.put(cell.getColumnIndex(), column);
                    break;
                }
            }
        }
        return columns;
    }

    // ------------------------------------------------------------- the cells

    private static void read(Cell cell, AdmissionColumn column, boolean date1904,
                             Map<AdmissionColumn, String> values, Map<AdmissionColumn, String> problems) {
        if (cell == null || cell.getType() == CellType.EMPTY) {
            return;
        }
        if (cell.getType() == CellType.ERROR) {
            problems.put(column, "The cell shows an Excel error (%s). Type the value instead.".formatted(cell.getRawValue()));
            return;
        }
        BigDecimal number = numberOf(cell);
        String text = number != null ? null : plain(cell);
        if (number == null && text == null) {
            return;
        }
        try {
            String value = switch (column.kind()) {
                case TEXT -> number != null ? wholeOrPlain(number) : text;
                case DATE -> (number != null ? fromSerial(number, date1904) : date(text)).toString();
                case PHONE -> number != null ? phoneFromNumber(number) : phoneFromText(text);
                case GENDER -> gender(number != null ? wholeOrPlain(number) : text).name();
                case RELATIONSHIP -> relationship(number != null ? wholeOrPlain(number) : text).name();
            };
            values.put(column, value);
        } catch (IllegalArgumentException problem) {
            problems.put(column, problem.getMessage());
        }
    }

    /** The number in a number cell, or a formula's saved number; null for text. */
    private static BigDecimal numberOf(Cell cell) {
        if (cell.getType() == CellType.NUMBER) {
            return cell.asNumber();
        }
        if (cell.getType() == CellType.FORMULA && cell.getRawValue() != null) {
            try {
                return new BigDecimal(cell.getRawValue().trim());
            } catch (NumberFormatException notANumber) {
                return null;
            }
        }
        return null;
    }

    /** A text cell's text, trimmed; null when blank. */
    private static String plain(Cell cell) {
        if (cell == null || cell.getType() == CellType.EMPTY) {
            return null;
        }
        String text = switch (cell.getType()) {
            case STRING -> cell.asString();
            case BOOLEAN -> String.valueOf(cell.asBoolean());
            default -> cell.getRawValue();
        };
        if (text == null) {
            return null;
        }
        text = text.replace(' ', ' ').strip();
        return text.isEmpty() ? null : text;
    }

    /** 12, not 12.0 or 1.2E+1. */
    static String wholeOrPlain(BigDecimal number) {
        BigDecimal stripped = number.stripTrailingZeros();
        return stripped.scale() <= 0 ? stripped.toBigInteger().toString() : stripped.toPlainString();
    }

    static LocalDate fromSerial(BigDecimal serial, boolean date1904) {
        // Below 1950 (18264) it is a number typed into a date column, such as
        // a year, not a date of birth; above 9999-12-31 it is no date at all.
        if (serial.compareTo(BigDecimal.valueOf(18264)) < 0 || serial.compareTo(BigDecimal.valueOf(2958465)) > 0) {
            throw new IllegalArgumentException("%s is not a date. Write it as DD-MM-YYYY.".formatted(wholeOrPlain(serial)));
        }
        long days = serial.longValue(); // the time of day, if any, is dropped
        return (date1904 ? EXCEL_EPOCH_1904 : EXCEL_EPOCH).plusDays(days);
    }

    static LocalDate date(String text) {
        String value = text.strip();
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(value, format);
            } catch (DateTimeParseException tryNext) {
                // next format
            }
        }
        throw new IllegalArgumentException(
                "\"%s\" is not a date. Write it as DD-MM-YYYY, with the year in full.".formatted(value));
    }

    /**
     * A phone number Excel stored as a number: 9845012345, or 9.845012345E9
     * as it shows it, is exactly 9845012345; 91 and ten digits is +91. A
     * landline loses its leading 0 that way: ten digits starting 1 to 5 can
     * only be one (no mobile number starts so), and get it back. Area codes
     * starting 6 to 8 cannot be told from a mobile number, which is why the
     * sample's phone columns are text.
     */
    static String phoneFromNumber(BigDecimal number) {
        BigDecimal whole = number.stripTrailingZeros();
        if (whole.scale() > 0 || whole.signum() < 0) {
            throw new IllegalArgumentException("%s is not a phone number.".formatted(whole.toPlainString()));
        }
        return phoneFromDigits(whole.toBigInteger().toString(), true);
    }

    /** As typed, except a number that Excel turned into 9845012345.0 or that is just 91 and ten digits. */
    static String phoneFromText(String text) {
        String value = text.strip();
        if (SCIENTIFIC.matcher(value).matches()) {
            // Saved as text after Excel showed it shortened: digits may already be lost.
            throw new IllegalArgumentException(
                    "\"%s\" is how Excel shows a long number, and digits may be lost. Type the phone number again in a text cell."
                            .formatted(value));
        }
        var pointZero = WHOLE_WITH_POINT_ZERO.matcher(value);
        if (pointZero.matches()) {
            value = pointZero.group(1);
        }
        return DIGITS.matcher(value).matches() ? phoneFromDigits(value, false) : value;
    }

    private static String phoneFromDigits(String digits, boolean leadingZeroLost) {
        if (digits.length() == 12 && digits.startsWith("91")) {
            return "+91 " + digits.substring(2);
        }
        if (leadingZeroLost && digits.length() == 10 && "12345".indexOf(digits.charAt(0)) >= 0) {
            return "0" + digits;
        }
        return digits;
    }

    static Gender gender(String text) {
        return switch (text.strip().toLowerCase(Locale.ROOT)) {
            case "m", "male", "boy" -> Gender.MALE;
            case "f", "female", "girl" -> Gender.FEMALE;
            case "o", "other" -> Gender.OTHER;
            default -> throw new IllegalArgumentException(
                    "\"%s\" is not a gender. Write Male, Female or Other (or M or F).".formatted(text.strip()));
        };
    }

    static Relationship relationship(String text) {
        return switch (text.strip().toLowerCase(Locale.ROOT)) {
            case "father" -> Relationship.FATHER;
            case "mother" -> Relationship.MOTHER;
            case "guardian" -> Relationship.GUARDIAN;
            case "grandparent", "grandfather", "grandmother" -> Relationship.GRANDPARENT;
            case "sibling", "brother", "sister" -> Relationship.SIBLING;
            case "other" -> Relationship.OTHER;
            default -> throw new IllegalArgumentException(
                    "\"%s\" is not a relationship. Write Father, Mother, Guardian, Grandparent, Sibling or Other."
                            .formatted(text.strip()));
        };
    }
}
