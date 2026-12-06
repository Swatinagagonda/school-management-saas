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
            boolean locked) {
    }

    /** PICTURE (2026-12-03): the school's own card picture, filling its box; the details print on top. */
    public enum Type { TEXT, FIELD, PHOTO, LOGO, SIGNATURE, RECT, CIRCLE, LINE, QR, BARCODE, PICTURE }

    /**
     * The details a card can show. On purpose there is no date of birth, admission number, parent or home address:
     * a lost card is read by strangers (owner, 2026-10-30). Staff details print only on staff cards.
     */
    public enum Field {
        SCHOOL_NAME, SCHOOL_ADDRESS, SCHOOL_PHONE, SESSION, VALID_TILL,
        NAME, CLASS_SECTION, ROLL_NUMBER, BLOOD_GROUP,
        DESIGNATION, EMPLOYEE_ID, DEPARTMENT, JOINING_DATE
    }
}
