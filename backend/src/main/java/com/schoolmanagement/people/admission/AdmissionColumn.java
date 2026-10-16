package com.schoolmanagement.people.admission;

import java.util.List;
import java.util.Locale;

/**
 * The columns of a bulk admission file (STEP 2B-b).
 *
 * <p>The one list both the sample file and the reader are built from, so the
 * file a school downloads is always the file the reader understands. Columns
 * are found by their header, so their order in a school's file does not
 * matter; a header is compared without case, spaces, punctuation or the
 * required-mark, and a few common alternatives are accepted.
 */
public enum AdmissionColumn {

    FIRST_NAME("First name", Kind.TEXT, true, "Asha"),
    LAST_NAME("Last name", Kind.TEXT, true, "Rao"),
    GENDER("Gender", Kind.GENDER, true, "Female", "sex"),
    DATE_OF_BIRTH("Date of birth", Kind.DATE, true, "15-06-2015", "dob", "birth date"),
    ROLL_NUMBER("Roll no.", Kind.TEXT, false, "12", "roll number", "roll"),
    BLOOD_GROUP("Blood group", Kind.TEXT, false, "B+"),
    RELIGION("Religion", Kind.TEXT, false, ""),
    NATIONALITY("Nationality", Kind.TEXT, false, "Indian"),
    PREVIOUS_SCHOOL("Previous school", Kind.TEXT, false, ""),
    ADDRESS("Address", Kind.TEXT, false, "12 Temple Road"),
    CITY("City", Kind.TEXT, false, "Mysuru"),
    PHONE("Student phone", Kind.PHONE, false, ""),
    EMAIL("Student email", Kind.TEXT, false, ""),

    PARENT1_RELATIONSHIP("Parent 1 relationship", Kind.RELATIONSHIP, true, "Mother"),
    PARENT1_FIRST_NAME("Parent 1 first name", Kind.TEXT, true, "Lata"),
    PARENT1_LAST_NAME("Parent 1 last name", Kind.TEXT, true, "Rao"),
    PARENT1_PHONE("Parent 1 phone", Kind.PHONE, true, "98450 12345"),
    PARENT1_EMAIL("Parent 1 email", Kind.TEXT, false, ""),
    PARENT1_OCCUPATION("Parent 1 occupation", Kind.TEXT, false, "Teacher"),

    PARENT2_RELATIONSHIP("Parent 2 relationship", Kind.RELATIONSHIP, false, "Father"),
    PARENT2_FIRST_NAME("Parent 2 first name", Kind.TEXT, false, "Ravi"),
    PARENT2_LAST_NAME("Parent 2 last name", Kind.TEXT, false, "Rao"),
    PARENT2_PHONE("Parent 2 phone", Kind.PHONE, false, "+91 98450 67890"),
    PARENT2_EMAIL("Parent 2 email", Kind.TEXT, false, ""),
    PARENT2_OCCUPATION("Parent 2 occupation", Kind.TEXT, false, "");

    /** How a cell of this column is read. */
    public enum Kind {
        TEXT, DATE, PHONE, GENDER, RELATIONSHIP
    }

    /** Parent 2's columns: all optional, but once one is filled, these are needed. */
    public static final List<AdmissionColumn> PARENT2_NEEDED =
            List.of(PARENT2_RELATIONSHIP, PARENT2_FIRST_NAME, PARENT2_LAST_NAME, PARENT2_PHONE);

    private final String header;
    private final Kind kind;
    private final boolean required;
    private final String example;
    private final List<String> alternatives;

    AdmissionColumn(String header, Kind kind, boolean required, String example, String... alternatives) {
        this.header = header;
        this.kind = kind;
        this.required = required;
        this.example = example;
        this.alternatives = List.of(alternatives);
    }

    public String header() {
        return header;
    }

    public Kind kind() {
        return kind;
    }

    public boolean required() {
        return required;
    }

    public String example() {
        return example;
    }

    public boolean isParent2() {
        return name().startsWith("PARENT2_");
    }

    /** Whether a header in a school's file names this column. */
    public boolean matches(String fileHeader) {
        String key = key(fileHeader);
        return !key.isEmpty() && (key.equals(key(header)) || alternatives.stream().anyMatch(a -> key.equals(key(a))));
    }

    /** "Parent 1 phone *" and "parent1phone" are the same header. */
    static String key(String header) {
        return header == null ? "" : header.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
