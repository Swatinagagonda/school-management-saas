package com.schoolmanagement.people.idcard;

import com.schoolmanagement.people.idcard.CardLayout.Field;
import com.schoolmanagement.people.idcard.CardLayout.Layer;
import com.schoolmanagement.people.idcard.CardLayout.Type;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The ready-made card looks besides Classic (owner, 2026-11-30): Modern upright and Modern sideways, our own design.
 * Each is drawn from the school's simple choices on the Design page: the colour, where the logo goes, which details
 * show, and whether the back prints. The back has the school's return address and a signature line, and on staff
 * cards their QR code; student cards never get a QR code or barcode (student attendance is taken by hand).
 */
public final class BuiltInDesigns {

    public enum Kind { STUDENT, STAFF }

    /**
     * The school's choices for one kind of card. {@code details} are IdCardTemplate.Field names, in order.
     * {@code roundPhoto} and {@code largeText} (2026-12-03): a round photo; the name and details a size larger.
     */
    record Style(String colour, String accent, boolean logoLeft, List<String> details, boolean back,
                 boolean roundPhoto, boolean largeText, boolean nameOwnLine) {

        /** The school name beside the logo, as before 2026-12-06. */
        Style(String colour, String accent, boolean logoLeft, List<String> details, boolean back,
              boolean roundPhoto, boolean largeText) {
            this(colour, accent, logoLeft, details, back, roundPhoto, largeText, false);
        }

        /** Square photo, normal text. */
        Style(String colour, String accent, boolean logoLeft, List<String> details, boolean back) {
            this(colour, accent, logoLeft, details, back, false, false, false);
        }
    }

    /** How much larger "Large" text is: enough to read from further off, not so much a long name will not fit. */
    static final double LARGE_TEXT = 1.15;

    /** Layers whose text grows with "Large": the name, its line under it, and the details. */
    private static final java.util.Set<String> GROWS = java.util.Set.of("Name", "Designation", "Class");

    /**
     * The photo shape and text size applied to a look (2026-12-03). A round photo is the largest circle that fits the
     * photo's place, centred in it; large text is the name, the line under it and the details, 15% larger. The
     * header, the back and everything else stay as they are.
     */
    static CardLayout shaped(CardLayout layout, Style style) {
        if (!style.roundPhoto() && !style.largeText()) {
            return layout;
        }
        List<Layer> front = layout.front().stream().map(layer -> shaped(layer, style)).toList();
        return new CardLayout(layout.widthMm(), layout.heightMm(), layout.cornerMm(), layout.background(), front,
                layout.back());
    }

    private static Layer shaped(Layer l, Style style) {
        if (l.type() == Type.PHOTO && style.roundPhoto()) {
            double side = Math.min(l.w(), l.h());
            return new Layer(l.id(), l.type(), l.name(), l.x() + (l.w() - side) / 2, l.y() + (l.h() - side) / 2, side,
                    side, l.text(), l.field(), l.fill(), l.stroke(), l.strokeWidth(), l.radius(), l.size(), l.color(),
                    l.bold(), l.align(), "CIRCLE", l.hidden(), l.locked());
        }
        boolean detail = l.field() != null && FIELDS.containsValue(l.field());
        if (style.largeText() && (l.type() == Type.TEXT || l.type() == Type.FIELD) && (GROWS.contains(l.name()) || detail)) {
            return new Layer(l.id(), l.type(), l.name(), l.x(), l.y(), l.w(), l.h(), l.text(), l.field(), l.fill(),
                    l.stroke(), l.strokeWidth(), l.radius(), l.size() * LARGE_TEXT, l.color(), l.bold(), l.align(),
                    l.shape(), l.hidden(), l.locked());
        }
        return l;
    }

    private static final String INK = "#111827";
    private static final String MUTED = "#4B5563";
    private static final String SOFT = "#EEF2F7";
    private static final String PALE = "#D6E2F3";

    /** The details' labels, short enough for the card. */
    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("CLASS_SECTION", "CLASS"), Map.entry("ROLL_NUMBER", "ROLL NO"), Map.entry("BLOOD_GROUP", "BLOOD"),
            Map.entry("VALID_TILL", "VALID TILL"), Map.entry("EMPLOYEE_ID", "EMP ID"), Map.entry("DEPARTMENT", "DEPT"),
            Map.entry("JOINING_DATE", "JOINED"),
            // A child's further details (2026-12-06), off until chosen.
            Map.entry("DATE_OF_BIRTH", "BORN"), Map.entry("ADMISSION_NUMBER", "ADM NO"), Map.entry("GENDER", "GENDER"),
            Map.entry("STUDENT_PHONE", "PHONE"), Map.entry("FATHER_NAME", "FATHER"), Map.entry("MOTHER_NAME", "MOTHER"),
            Map.entry("PARENT_PHONE", "PARENT PH"), Map.entry("EMERGENCY_CONTACT", "EMERGENCY"),
            Map.entry("HOME_ADDRESS", "ADDRESS"), Map.entry("ACADEMIC_YEAR", "YEAR"),
            // A member of staff's further details (2026-12-06), off until chosen.
            Map.entry("STAFF_PHONE", "PHONE"), Map.entry("EMAIL", "EMAIL"), Map.entry("QUALIFICATION", "QUALIF."),
            Map.entry("STAFF_TYPE", "TYPE"));

    private static final Map<String, Field> FIELDS = Map.ofEntries(
            Map.entry("CLASS_SECTION", Field.CLASS_SECTION), Map.entry("ROLL_NUMBER", Field.ROLL_NUMBER),
            Map.entry("BLOOD_GROUP", Field.BLOOD_GROUP), Map.entry("VALID_TILL", Field.VALID_TILL),
            Map.entry("EMPLOYEE_ID", Field.EMPLOYEE_ID), Map.entry("DEPARTMENT", Field.DEPARTMENT),
            Map.entry("JOINING_DATE", Field.JOINING_DATE),
            Map.entry("DATE_OF_BIRTH", Field.DATE_OF_BIRTH), Map.entry("ADMISSION_NUMBER", Field.ADMISSION_NUMBER),
            Map.entry("GENDER", Field.GENDER), Map.entry("STUDENT_PHONE", Field.STUDENT_PHONE),
            Map.entry("FATHER_NAME", Field.FATHER_NAME), Map.entry("MOTHER_NAME", Field.MOTHER_NAME),
            Map.entry("PARENT_PHONE", Field.PARENT_PHONE), Map.entry("EMERGENCY_CONTACT", Field.EMERGENCY_CONTACT),
            Map.entry("HOME_ADDRESS", Field.HOME_ADDRESS), Map.entry("ACADEMIC_YEAR", Field.ACADEMIC_YEAR),
            Map.entry("STAFF_PHONE", Field.STAFF_PHONE), Map.entry("EMAIL", Field.EMAIL),
            Map.entry("QUALIFICATION", Field.QUALIFICATION), Map.entry("STAFF_TYPE", Field.STAFF_TYPE));

    private BuiltInDesigns() {
    }

    static CardLayout upright(Kind kind, Style style) {
        boolean staff = kind == Kind.STAFF;
        double w = CardLayout.SHORT;
        double logoX = style.logoLeft() ? 3 : w - 14;
        double nameX = style.logoLeft() ? 15.5 : 3;
        List<Layer> front = new ArrayList<>(List.of(
                rect("Band", 0, 0, w, 23, style.colour(), 0),
                rect("Band edge", 0, 23, w, 1.2, style.accent(), 0)));
        if (style.nameOwnLine()) {
            front.addAll(nameOnItsOwnLine(w, staff, "#FFFFFF", PALE));
        } else {
            front.addAll(List.of(
                    image(Type.LOGO, "Logo", logoX, 3, 11, 11),
                    field("School name", Field.SCHOOL_NAME, nameX, 3, w - 18.5, 9, 8.5, "#FFFFFF", true, "LEFT"),
                    text("Card title", staff ? "STAFF IDENTITY CARD" : "STUDENT IDENTITY CARD", nameX, 13, w - 18.5, 5,
                            5.5, PALE, true, "LEFT"),
                    field("Session", Field.SESSION, 3, 17, w - 6, 4.5, 5.5, PALE, false,
                            style.logoLeft() ? "RIGHT" : "LEFT")));
        }
        front.addAll(List.of(
                photo("Photo", (w - 24) / 2, 27, 24, 29, style.colour()),
                field("Name", Field.NAME, 3, 57.5, w - 6, 6.5, 10, INK, true, "CENTER")));
        List<String> rows = new ArrayList<>(style.details());
        double top = 68.5;
        if (staff) {
            front.add(field("Designation", Field.DESIGNATION, 3, 63.5, w - 6, 4.5, 7, style.colour(), true, "CENTER"));
        } else if (rows.remove("CLASS_SECTION")) {
            front.add(field("Class", Field.CLASS_SECTION, 3, 63.5, w - 6, 4.5, 7, style.colour(), true, "CENTER"));
        } else {
            top = 64.5;
        }
        double foot = CardLayout.LONG - 3;
        if (!rows.isEmpty()) {
            double rowH = Math.min(4.6, (foot - 1.5 - top - 1.2) / rows.size());
            front.add(rect("Details box", 3, top, w - 6, rows.size() * rowH + 1.2, SOFT, 1.5));
            for (int i = 0; i < rows.size(); i++) {
                double y = top + 0.6 + i * rowH;
                front.add(label(rows.get(i), 5, y, 16, rowH - 0.2));
                front.add(field(LABELS.get(rows.get(i)), FIELDS.get(rows.get(i)), 21, y, w - 26, rowH - 0.2, 6.5, INK,
                        true, "LEFT"));
            }
        }
        front.add(rect("Foot", 0, foot, w, 3, style.colour(), 0));
        return new CardLayout(w, CardLayout.LONG, 3, "#FFFFFF", front, style.back() ? uprightBack(w, staff, style) : null);
    }

    static CardLayout sideways(Kind kind, Style style) {
        boolean staff = kind == Kind.STAFF;
        double w = CardLayout.LONG;
        double h = CardLayout.SHORT;
        double logoX = style.logoLeft() ? 3 : w - 13;
        double nameX = style.logoLeft() ? 15 : 3;
        List<Layer> front = new ArrayList<>(List.of(
                rect("Band", 0, 0, w, 14, style.colour(), 0),
                rect("Band edge", 0, 14, w, 1, style.accent(), 0),
                image(Type.LOGO, "Logo", logoX, 2, 10, 10),
                field("School name", Field.SCHOOL_NAME, nameX, 1.8, w - 18, 7, 8.5, "#FFFFFF", true, "LEFT"),
                text("Card title", staff ? "STAFF IDENTITY CARD" : "STUDENT IDENTITY CARD", nameX, 8.5, w - 18, 4,
                        5.5, PALE, true, "LEFT"),
                photo("Photo", 4, 18, 22, 27, style.colour()),
                field("Name", Field.NAME, 30, 18, w - 33, 6.5, 10, INK, true, "LEFT")));
        List<String> rows = new ArrayList<>(style.details());
        double top = 30.5;
        if (staff) {
            front.add(field("Designation", Field.DESIGNATION, 30, 24.5, w - 33, 4.5, 7, style.colour(), true, "LEFT"));
        } else if (rows.remove("CLASS_SECTION")) {
            front.add(field("Class", Field.CLASS_SECTION, 30, 24.5, w - 33, 4.5, 7, style.colour(), true, "LEFT"));
        } else {
            top = 26;
        }
        double rowH = rows.isEmpty() ? 0 : Math.min(4.8, (h - 3.5 - top) / rows.size());
        for (int i = 0; i < rows.size(); i++) {
            double y = top + i * rowH;
            front.add(label(rows.get(i), 30, y, 16, rowH - 0.4));
            front.add(field(LABELS.get(rows.get(i)), FIELDS.get(rows.get(i)), 47, y, w - 50, rowH - 0.4, 6.5, INK, true,
                    "LEFT"));
        }
        front.add(rect("Foot", 0, h - 2.5, w, 2.5, style.colour(), 0));
        return new CardLayout(w, h, 3, "#FFFFFF", front, style.back() ? sidewaysBack(w, h, staff, style) : null);
    }

    /**
     * The school's own card picture (2026-12-03), standing: it fills the card, and the photo, the name and the details
     * print on top, the name and details on white so they read on any picture. No QR code on a student card.
     */
    static CardLayout ownPicture(Kind kind, Style style) {
        boolean staff = kind == Kind.STAFF;
        double w = CardLayout.SHORT;
        List<Layer> front = new ArrayList<>(List.of(
                image(Type.PICTURE, "Card picture", 0, 0, w, CardLayout.LONG),
                photo("Photo", (w - 24) / 2, 24, 24, 29, style.colour()),
                rect("Name box", 3, 55, w - 6, staff || style.details().contains("CLASS_SECTION") ? 12 : 8, "#FFFFFF", 1.5),
                field("Name", Field.NAME, 4, 56, w - 8, 6, 10, INK, true, "CENTER")));
        List<String> rows = new ArrayList<>(style.details());
        double top = 65;
        if (staff) {
            front.add(field("Designation", Field.DESIGNATION, 4, 61.5, w - 8, 4.5, 7, style.colour(), true, "CENTER"));
            top = 68.5;
        } else if (rows.remove("CLASS_SECTION")) {
            front.add(field("Class", Field.CLASS_SECTION, 4, 61.5, w - 8, 4.5, 7, style.colour(), true, "CENTER"));
            top = 68.5;
        }
        double foot = CardLayout.LONG - 3;
        if (!rows.isEmpty()) {
            double rowH = Math.min(4.6, (foot - top - 1.2) / rows.size());
            front.add(rect("Details box", 3, top, w - 6, rows.size() * rowH + 1.2, "#FFFFFF", 1.5));
            for (int i = 0; i < rows.size(); i++) {
                double y = top + 0.6 + i * rowH;
                front.add(label(rows.get(i), 5, y, 16, rowH - 0.2));
                front.add(field(LABELS.get(rows.get(i)), FIELDS.get(rows.get(i)), 21, y, w - 26, rowH - 0.2, 6.5, INK,
                        true, "LEFT"));
            }
        }
        return new CardLayout(w, CardLayout.LONG, 3, "#FFFFFF", front, style.back() ? uprightBack(w, staff, style) : null);
    }

    /**
     * The school name on its own line, larger (owner, 2026-12-06), at the top of an upright card: a small logo centred
     * at the top, the school's name across the card's full width (on two lines when long), then the card's title and
     * the session on one line. All within the top 22.6 mm, so the photo and everything under it stay where they are.
     */
    static List<Layer> nameOnItsOwnLine(double w, boolean staff, String nameColour, String smallColour) {
        return List.of(
                image(Type.LOGO, "Logo", (w - 9) / 2, 1.8, 9, 9),
                field("School name", Field.SCHOOL_NAME, 3, 11.2, w - 6, 7.2, 8.5, nameColour, true, "CENTER"),
                text("Card title", staff ? "STAFF IDENTITY CARD" : "STUDENT IDENTITY CARD", 3, 18.6, w - 6, 4, 5,
                        smallColour, true, "LEFT"),
                field("Session", Field.SESSION, 3, 18.6, w - 6, 4, 5, smallColour, false, "RIGHT"));
    }

    /** The upright back: where to return a found card, the signature line, and on a staff card its QR code. */
    private static List<Layer> uprightBack(double w, boolean staff, Style style) {
        double h = CardLayout.LONG;
        List<Layer> back = new ArrayList<>(List.of(
                rect("Band", 0, 0, w, 9, style.colour(), 0),
                text("Heading", "IF FOUND, PLEASE RETURN TO", 3, 2, w - 6, 5, 6.5, "#FFFFFF", true, "CENTER"),
                image(Type.LOGO, "Logo", (w - 12) / 2, 12, 12, 12),
                field("School name", Field.SCHOOL_NAME, 3, 25, w - 6, 8, 8, INK, true, "CENTER"),
                field("Address", Field.SCHOOL_ADDRESS, 3, 33, w - 6, 8, 6, MUTED, false, "CENTER"),
                field("Phone", Field.SCHOOL_PHONE, 3, 41, w - 6, 4.5, 7, style.colour(), true, "CENTER"),
                text("Rules", "Carry this card in school every day. It cannot be lent to anyone else.",
                        4, 47, w - 8, 6, 5.5, MUTED, false, "CENTER")));
        double signLeft = staff ? w - 26 : (w - 22) / 2;
        back.add(image(Type.SIGNATURE, "Signature", signLeft, 63, 22, 7));
        back.add(rect("Signature line", signLeft, 70.4, 22, 0.25, INK, 0));
        back.add(text("Principal", "Principal", signLeft, 70.8, 22, 3.5, 5.5, MUTED, false, "CENTER"));
        if (staff) {
            back.add(image(Type.QR, "QR code", 4, 60, 16, 16));
        }
        back.add(rect("Foot", 0, h - 2.5, w, 2.5, style.colour(), 0));
        return back;
    }

    /** The sideways back: the school's details down the left, the signature line on the right, a staff QR code. */
    private static List<Layer> sidewaysBack(double w, double h, boolean staff, Style style) {
        double column = w - 34;
        List<Layer> back = new ArrayList<>(List.of(
                rect("Band", 0, 0, w, 8, style.colour(), 0),
                text("Heading", "IF FOUND, PLEASE RETURN TO", 3, 1.6, w - 6, 5, 6.5, "#FFFFFF", true, "CENTER"),
                image(Type.LOGO, "Logo", 4, 11, 10, 10),
                field("School name", Field.SCHOOL_NAME, 16, 11, column - 12, 10, 7.5, INK, true, "LEFT"),
                field("Address", Field.SCHOOL_ADDRESS, 4, 22.5, column, 7, 6, MUTED, false, "LEFT"),
                field("Phone", Field.SCHOOL_PHONE, 4, 29.5, column, 4.5, 7, style.colour(), true, "LEFT"),
                text("Rules", "Carry this card in school every day. It cannot be lent to anyone else.",
                        4, 35, column, 7, 5.5, MUTED, false, "LEFT"),
                image(Type.SIGNATURE, "Signature", w - 27, 34, 23, 7),
                rect("Signature line", w - 27, 41.4, 23, 0.25, INK, 0),
                text("Principal", "Principal", w - 27, 41.8, 23, 3.5, 5.5, MUTED, false, "CENTER")));
        if (staff) {
            back.add(image(Type.QR, "QR code", w - 24, 11, 18, 18));
        }
        back.add(rect("Foot", 0, h - 2.5, w, 2.5, style.colour(), 0));
        return back;
    }

    // =====================================================================

    private static int counter;

    private static synchronized String id() {
        return "L" + (++counter);
    }

    private static Layer label(String detail, double x, double y, double w, double h) {
        return new Layer(id(), Type.TEXT, LABELS.get(detail) + " label", x, y, w, h, LABELS.get(detail), FIELDS.get(detail),
                null, null, 0, 0, 5.5, MUTED, true, "LEFT", null, false, false);
    }

    static Layer rect(String name, double x, double y, double w, double h, String fill, double radius) {
        return new Layer(id(), Type.RECT, name, x, y, w, h, null, null, fill, null, 0, radius, 0, null, false, null,
                null, false, false);
    }

    static Layer text(String name, String words, double x, double y, double w, double h, double size, String color,
                      boolean bold, String align) {
        return new Layer(id(), Type.TEXT, name, x, y, w, h, words, null, null, null, 0, 0, size, color, bold, align,
                null, false, false);
    }

    static Layer field(String name, Field field, double x, double y, double w, double h, double size, String color,
                       boolean bold, String align) {
        return new Layer(id(), Type.FIELD, name, x, y, w, h, null, field, null, null, 0, 0, size, color, bold, align,
                null, false, false);
    }

    private static Layer photo(String name, double x, double y, double w, double h, String colour) {
        return new Layer(id(), Type.PHOTO, name, x, y, w, h, null, null, null, colour, 0.4, 2.5, 0, null, false, null,
                "RECT", false, false);
    }

    static Layer image(Type type, String name, double x, double y, double w, double h) {
        return new Layer(id(), type, name, x, y, w, h, null, null, null, null, 0, 0, 0, null, false, null, null,
                false, false);
    }
}
