package com.schoolmanagement.people.idcard;

import java.awt.Color;
import java.util.List;

/**
 * How an ID card looks: its colours, where the logo sits, and which details
 * it prints, in order. {@link IdCardPdf} draws whatever template it is given,
 * so a new design is a new template here, not new drawing code.
 *
 * <p>One design ships ({@link #CLASSIC}, the owner's sample of 2026-10-30).
 * Each school's own colour, logo corner and details are applied to it by
 * {@link IdCardDesignPolicy}, the one place that knows what a school may
 * choose. A second or third design is another constant here, offered by that
 * policy. There is deliberately no card designer.
 *
 * @param brand       the header band and the strip down the left
 * @param accent      the first curve along the strip
 * @param accent2     the second curve along the strip
 * @param body        the card's background below the band
 * @param logo        where the school's logo sits
 * @param fields      the details under a child's name, in order. Only
 *                    these may ever appear: never the date of birth,
 *                    admission number or parent's details (owner, 2026-10-30)
 * @param staffFields the details under a member of staff's name and
 *                    designation, in order. Never their personal phone, home
 *                    address, date of birth, salary or Aadhaar (owner, 2026-10-31)
 * @param showSession the session written up the strip
 */
record IdCardTemplate(
        String id,
        Color brand,
        Color accent,
        Color accent2,
        Color body,
        LogoPosition logo,
        List<Field> fields,
        List<Field> staffFields,
        boolean showSession
) {

    enum LogoPosition {
        /** In the header band's top right corner, the school's name beside it. */
        HEADER_RIGHT,
        /** In the header band's top left corner, the school's name beside it. */
        HEADER_LEFT
    }

    /** A detail a card may print under the name: a child's, or a member of staff's. */
    enum Field {
        CLASS_SECTION("CLASS & SEC"),
        ROLL_NUMBER("ROLL NO"),
        EMPLOYEE_ID("EMP ID"),
        DEPARTMENT("DEPT / SUBJECT"),
        BLOOD_GROUP("BLOOD GROUP"),
        JOINING_DATE("JOINED"),
        VALID_TILL("VALID TILL"),
        // A child's further details (owner, 2026-12-06): each off until the school chooses it.
        DATE_OF_BIRTH("DATE OF BIRTH"),
        ADMISSION_NUMBER("ADMISSION NO"),
        GENDER("GENDER"),
        STUDENT_PHONE("PHONE"),
        FATHER_NAME("FATHER"),
        MOTHER_NAME("MOTHER"),
        PARENT_PHONE("PARENT PHONE"),
        EMERGENCY_CONTACT("EMERGENCY"),
        HOME_ADDRESS("ADDRESS"),
        ACADEMIC_YEAR("ACADEMIC YEAR"),
        // A member of staff's further details (owner, 2026-12-06), with date of birth, address and year above.
        STAFF_PHONE("PHONE"),
        EMAIL("EMAIL"),
        QUALIFICATION("QUALIFICATION"),
        STAFF_TYPE("STAFF TYPE");

        final String label;

        Field(String label) {
            this.label = label;
        }
    }

    /** The owner's sample: navy, a green and a yellow curve, the logo top right. */
    static final IdCardTemplate CLASSIC = new IdCardTemplate(
            "classic",
            new Color(13, 43, 84),
            new Color(46, 158, 68),
            new Color(242, 183, 5),
            new Color(241, 246, 252),
            LogoPosition.HEADER_RIGHT,
            List.of(Field.CLASS_SECTION, Field.ROLL_NUMBER, Field.BLOOD_GROUP, Field.VALID_TILL),
            List.of(Field.EMPLOYEE_ID, Field.DEPARTMENT, Field.BLOOD_GROUP, Field.JOINING_DATE, Field.VALID_TILL),
            true);

    IdCardTemplate {
        fields = List.copyOf(fields);
        staffFields = List.copyOf(staffFields);
    }

    /** The same design in a school's own colour. */
    IdCardTemplate withBrand(Color colour) {
        return new IdCardTemplate(id, colour, accent, accent2, body, logo, fields, staffFields, showSession);
    }

    /** The two curves along the strip: the first beside the strip, the second outside it. */
    IdCardTemplate withAccents(Color first, Color second) {
        return new IdCardTemplate(id, brand, first, second, body, logo, fields, staffFields, showSession);
    }

    IdCardTemplate withLogo(LogoPosition position) {
        return new IdCardTemplate(id, brand, accent, accent2, body, position, fields, staffFields, showSession);
    }

    IdCardTemplate withFields(List<Field> chosen) {
        return new IdCardTemplate(id, brand, accent, accent2, body, logo, chosen, staffFields, showSession);
    }

    IdCardTemplate withStaffFields(List<Field> chosen) {
        return new IdCardTemplate(id, brand, accent, accent2, body, logo, fields, chosen, showSession);
    }
}
