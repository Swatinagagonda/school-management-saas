package com.schoolmanagement.people.idcard;

import java.util.List;

/**
 * A card design as the designer draws it (owner, 2026-11-30): the card's size in millimetres and what is on each
 * side, back to front. Positions are millimetres from the card's top-left corner. {@code back} is null for a card
 * printed on one side only. Stored as JSON; the same shape the browser's designer edits.
 */
public record CardLayout(double widthMm, double heightMm, double cornerMm, String background,
                         List<Layer> front, List<Layer> back, String font) {

    /** A PVC card standing up, as most school cards are: 54 x 85.6 mm (CR80). */
    public static final double SHORT = 53.98;
    public static final double LONG = 85.6;

    public CardLayout {
        front = front == null ? List.of() : List.copyOf(front);
        back = back == null ? null : List.copyOf(back);
        background = background == null || background.isBlank() ? "#FFFFFF" : background;
        // The typeface (2026-12-03): a PdfFonts.Family name; Noto Sans unless a card style chose another.
        font = font == null || font.isBlank() ? "NOTO_SANS" : font;
    }

    /** A layout in Noto Sans, as every card was before the style editor's font choice. */
    public CardLayout(double widthMm, double heightMm, double cornerMm, String background, List<Layer> front,
                      List<Layer> back) {
        this(widthMm, heightMm, cornerMm, background, front, back, null);
    }

    public boolean portrait() {
        return heightMm >= widthMm;
    }

    public CardLayout withoutBack() {
        return new CardLayout(widthMm, heightMm, cornerMm, background, front, null, font);
    }

    /** One thing on a card. Which properties matter depends on the {@link Type}. */
    public record Layer(
            String id,
            Type type,
            String name,
            double x, double y, double w, double h,
            /** TEXT: the words. */
            String text,
            /** FIELD: which detail; see {@link Field}. TEXT: shown only when this detail has a value. */
            Field field,
            /** RECT, CIRCLE: the inside colour (#RRGGBB), or null for none. */
            String fill,
            /** RECT, CIRCLE, LINE, PHOTO: the outline colour, or null for none. */
            String stroke,
            double strokeWidth,
            /** RECT, PHOTO: rounded corners, in millimetres. */
            double radius,
            /** TEXT, FIELD: the size in points. */
            double size,
            String color,
            boolean bold,
            /** TEXT, FIELD: LEFT, CENTER or RIGHT. */
            String align,
            /** PHOTO: RECT or CIRCLE. */
            String shape,
            boolean hidden,
            boolean locked,
            /** The free designer (owner, 2026-12-11): turned clockwise about its centre, in degrees. */
            double rotation,
            /** TEXT, FIELD: slanted, and underlined. */
            boolean italic,
            boolean underline,
            /** TEXT, FIELD: a PdfFonts.Family name for this text alone; null: the card's own font. */
            String font,
            /** ICON: which one (PHONE, PIN, DROP, MAIL, GLOBE, STAR), drawn in {@code fill}. */
            String icon) {

        /** A layer as drawn before the free designer (2026-12-11): upright, plain, in the card's font. */
        public Layer(String id, Type type, String name, double x, double y, double w, double h, String text,
                     Field field, String fill, String stroke, double strokeWidth, double radius, double size,
                     String color, boolean bold, String align, String shape, boolean hidden, boolean locked) {
            this(id, type, name, x, y, w, h, text, field, fill, stroke, strokeWidth, radius, size, color, bold, align,
                    shape, hidden, locked, 0, false, false, null, null);
        }
    }

    /** PICTURE (2026-12-03): the school's own card picture, filling its box; the details print on top. */
    public enum Type { TEXT, FIELD, PHOTO, LOGO, SIGNATURE, RECT, CIRCLE, LINE, QR, BARCODE, PICTURE, BACK_PICTURE, ICON }

    /**
     * The details a card can show. Until 2026-12-06 there was on purpose no date of birth, admission number, parent
     * or home address, as a lost card is read by strangers (owner, 2026-10-30). The owner then asked for them as
     * choices: each is off until a school turns it on, phone numbers and addresses included, and never Aadhaar.
     * Staff details print only on staff cards.
     */
    public enum Field {
        SCHOOL_NAME, SCHOOL_ADDRESS, SCHOOL_PHONE, SESSION, VALID_TILL,
        NAME, CLASS_SECTION, ROLL_NUMBER, BLOOD_GROUP,
        DESIGNATION, EMPLOYEE_ID, DEPARTMENT, JOINING_DATE,
        DATE_OF_BIRTH, ADMISSION_NUMBER, GENDER, STUDENT_PHONE, FATHER_NAME, MOTHER_NAME, PARENT_PHONE,
        EMERGENCY_CONTACT, HOME_ADDRESS, ACADEMIC_YEAR,
        STAFF_PHONE, EMAIL, QUALIFICATION, STAFF_TYPE
    }
}
