package com.schoolmanagement.people.idcard;

import com.schoolmanagement.people.idcard.CardLayout.Field;
import com.schoolmanagement.people.idcard.CardLayout.Layer;
import com.schoolmanagement.people.idcard.CardLayout.Type;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The ready-made card designs every school starts with (owner, 2026-11-30): our own looks, never stored, so a fix
 * here reaches every school. "Classic" is the card schools printed before the designer, drawn by {@link IdCardPdf}
 * with the school's own colour, logo position and details; the others are layouts any school can copy and edit.
 */
public final class BuiltInDesigns {

    public enum Kind { STUDENT, STAFF }

    /** A ready-made design: {@code layout} is null for Classic, which has its own drawing. */
    record BuiltIn(String id, Kind kind, String name, String description, CardLayout layout) {
    }

    static final String CLASSIC = "builtin-classic";

    private static final String NAVY = "#0D2B54";
    private static final String TEAL = "#0F766E";
    private static final String GOLD = "#F2B705";
    private static final String INK = "#111827";
    private static final String MUTED = "#4B5563";
    private static final String SOFT = "#EEF2F7";

    private BuiltInDesigns() {
    }

    static List<BuiltIn> all(Kind kind) {
        boolean staff = kind == Kind.STAFF;
        String who = staff ? "staff" : "student";
        return List.of(
                new BuiltIn(CLASSIC, kind, "Classic",
                        "The card printed before the designer: your colour, logo position and details from it.", null),
                new BuiltIn("builtin-modern-upright", kind, "Modern (upright)",
                        "A colour band with the logo, a large photo and the " + who + "'s details. Front and back.",
                        upright(staff)),
                new BuiltIn("builtin-modern-sideways", kind, "Modern (sideways)",
                        "Lying flat: the photo on the left, the details beside it. Front and back.",
                        sideways(staff)));
    }

    static Optional<BuiltIn> find(Kind kind, String id) {
        return all(kind).stream().filter(b -> b.id().equals(id)).findFirst();
    }

    /** A blank card to start from: white, the chosen way up, one side. */
    static CardLayout blank(boolean portrait) {
        return portrait
                ? new CardLayout(CardLayout.SHORT, CardLayout.LONG, 3, "#FFFFFF", List.of(), null)
                : new CardLayout(CardLayout.LONG, CardLayout.SHORT, 3, "#FFFFFF", List.of(), null);
    }

    // =====================================================================

    private static CardLayout upright(boolean staff) {
        double w = CardLayout.SHORT;
        List<Layer> front = new ArrayList<>(List.of(
                rect("Band", 0, 0, w, 23, NAVY, 0),
                rect("Band edge", 0, 23, w, 1.2, GOLD, 0),
                image(Type.LOGO, "Logo", 3, 3, 11, 11),
                field("School name", Field.SCHOOL_NAME, 15.5, 3, w - 18.5, 9, 8.5, "#FFFFFF", true, "LEFT"),
                text("Card title", staff ? "STAFF IDENTITY CARD" : "STUDENT IDENTITY CARD", 15.5, 13, w - 18.5, 5,
                        5.5, "#D6E2F3", true, "LEFT"),
                field("Session", Field.SESSION, 3, 17, w - 6, 4.5, 5.5, "#D6E2F3", false, "RIGHT"),
                photo("Photo", (w - 24) / 2, 27, 24, 29, "RECT", 2.5),
                field("Name", Field.NAME, 3, 57.5, w - 6, 6.5, 10, INK, true, "CENTER")));
        if (staff) {
            front.add(field("Designation", Field.DESIGNATION, 3, 63.5, w - 6, 4.5, 7, TEAL, true, "CENTER"));
            front.addAll(detailRows(68.5, w, List.of(
                    new Row("EMP ID", Field.EMPLOYEE_ID), new Row("DEPT", Field.DEPARTMENT),
                    new Row("BLOOD", Field.BLOOD_GROUP))));
        } else {
            front.add(field("Class", Field.CLASS_SECTION, 3, 63.5, w - 6, 4.5, 7, TEAL, true, "CENTER"));
            front.addAll(detailRows(68.5, w, List.of(
                    new Row("ROLL NO", Field.ROLL_NUMBER), new Row("BLOOD", Field.BLOOD_GROUP),
                    new Row("VALID TILL", Field.VALID_TILL))));
        }
        front.add(rect("Foot", 0, CardLayout.LONG - 3, w, 3, NAVY, 0));
        return new CardLayout(w, CardLayout.LONG, 3, "#FFFFFF", front, back(w, CardLayout.LONG, staff));
    }

    private static CardLayout sideways(boolean staff) {
        double w = CardLayout.LONG;
        double h = CardLayout.SHORT;
        List<Layer> front = new ArrayList<>(List.of(
                rect("Band", 0, 0, w, 14, NAVY, 0),
                rect("Band edge", 0, 14, w, 1, GOLD, 0),
                image(Type.LOGO, "Logo", 3, 2, 10, 10),
                field("School name", Field.SCHOOL_NAME, 15, 1.8, w - 18, 7, 8.5, "#FFFFFF", true, "LEFT"),
                text("Card title", staff ? "STAFF IDENTITY CARD" : "STUDENT IDENTITY CARD", 15, 8.5, w - 18, 4,
                        5.5, "#D6E2F3", true, "LEFT"),
                photo("Photo", 4, 18, 22, 27, "RECT", 2),
                field("Name", Field.NAME, 30, 18, w - 33, 6.5, 10, INK, true, "LEFT")));
        if (staff) {
            front.add(field("Designation", Field.DESIGNATION, 30, 24.5, w - 33, 4.5, 7, TEAL, true, "LEFT"));
            front.addAll(sideRows(30.5, w, List.of(
                    new Row("EMP ID", Field.EMPLOYEE_ID), new Row("DEPT", Field.DEPARTMENT),
                    new Row("BLOOD", Field.BLOOD_GROUP))));
        } else {
            front.add(field("Class", Field.CLASS_SECTION, 30, 24.5, w - 33, 4.5, 7, TEAL, true, "LEFT"));
            front.addAll(sideRows(30.5, w, List.of(
                    new Row("ROLL NO", Field.ROLL_NUMBER), new Row("BLOOD", Field.BLOOD_GROUP),
                    new Row("VALID TILL", Field.VALID_TILL))));
        }
        front.add(rect("Foot", 0, h - 2.5, w, 2.5, NAVY, 0));
        return new CardLayout(w, h, 3, "#FFFFFF", front, sidewaysBack(w, h, staff));
    }

    /** The back: where to return a found card, the principal's signature, and a staff card's code. */
    private static List<Layer> back(double w, double h, boolean staff) {
        boolean portrait = h >= w;
        List<Layer> back = new ArrayList<>(List.of(
                rect("Band", 0, 0, w, 9, NAVY, 0),
                text("Heading", "IF FOUND, PLEASE RETURN TO", 3, 2, w - 6, 5, 6.5, "#FFFFFF", true, "CENTER"),
                image(Type.LOGO, "Logo", (w - 12) / 2, 12, 12, 12),
                field("School name", Field.SCHOOL_NAME, 3, 25, w - 6, 8, 8, INK, true, "CENTER"),
                field("Address", Field.SCHOOL_ADDRESS, 3, 33, w - 6, 8, 6, MUTED, false, "CENTER"),
                field("Phone", Field.SCHOOL_PHONE, 3, 41, w - 6, 4.5, 7, NAVY, true, "CENTER"),
                text("Rules", "Carry this card in school every day. It cannot be lent to anyone else.",
                        4, portrait ? 47 : 45.5, w - 8, 6, 5.5, MUTED, false, "CENTER")));
        double footTop = h - 15;
        if (staff) {
            back.add(image(Type.QR, "QR code", 4, footTop - 1, 13, 13));
            back.add(image(Type.BARCODE, "Barcode", 20, footTop + 1, w - 24 - (portrait ? 0 : 30), 6));
        }
        double signLeft = portrait ? w - 26 : w - 30;
        if (portrait && staff) {
            // On a standing staff card the code takes the foot; the signature sits above it.
            back.add(image(Type.SIGNATURE, "Signature", w - 26, footTop - 13, 22, 7));
            back.add(rect("Signature line", w - 26, footTop - 5.6, 22, 0.25, INK, 0));
            back.add(text("Principal", "Principal", w - 26, footTop - 5.2, 22, 3.5, 5.5, MUTED, false, "CENTER"));
        } else {
            back.add(image(Type.SIGNATURE, "Signature", signLeft, footTop, 22, 7));
            back.add(rect("Signature line", signLeft, footTop + 7.4, 22, 0.25, INK, 0));
            back.add(text("Principal", "Principal", signLeft, footTop + 7.8, 22, 3.5, 5.5, MUTED, false, "CENTER"));
        }
        back.add(rect("Foot", 0, h - 2.5, w, 2.5, NAVY, 0));
        return back;
    }

    /**
     * The sideways back: the school's details down the left, the principal's signature on the right, and on a staff
     * card its QR code top right and its barcode along the foot.
     */
    private static List<Layer> sidewaysBack(double w, double h, boolean staff) {
        double column = w - 34;
        List<Layer> back = new ArrayList<>(List.of(
                rect("Band", 0, 0, w, 8, NAVY, 0),
                text("Heading", "IF FOUND, PLEASE RETURN TO", 3, 1.6, w - 6, 5, 6.5, "#FFFFFF", true, "CENTER"),
                image(Type.LOGO, "Logo", 4, 11, 10, 10),
                field("School name", Field.SCHOOL_NAME, 16, 11, column - 12, 10, 7.5, INK, true, "LEFT"),
                field("Address", Field.SCHOOL_ADDRESS, 4, 22.5, column, 7, 6, MUTED, false, "LEFT"),
                field("Phone", Field.SCHOOL_PHONE, 4, 29.5, column, 4.5, 7, NAVY, true, "LEFT"),
                text("Rules", "Carry this card in school every day. It cannot be lent to anyone else.",
                        4, 34.5, column, 7, 5.5, MUTED, false, "LEFT"),
                image(Type.SIGNATURE, "Signature", w - 27, 34, 23, 7),
                rect("Signature line", w - 27, 41.4, 23, 0.25, INK, 0),
                text("Principal", "Principal", w - 27, 41.8, 23, 3.5, 5.5, MUTED, false, "CENTER")));
        if (staff) {
            back.add(image(Type.QR, "QR code", w - 24, 11, 18, 18));
            back.add(image(Type.BARCODE, "Barcode", 4, 43, column - 6, 6));
        }
        back.add(rect("Foot", 0, h - 2.5, w, 2.5, NAVY, 0));
        return back;
    }

    private record Row(String label, Field field) {
    }

    /** A detail's label, left off when the detail has no value. */
    private static Layer label(Row row, double x, double y, double w, double h) {
        return new Layer(id(), Type.TEXT, row.label() + " label", x, y, w, h, row.label(), row.field(), null, null, 0, 0,
                5.5, MUTED, true, "LEFT", null, false, false);
    }

    private static List<Layer> detailRows(double top, double w, List<Row> rows) {
        List<Layer> layers = new ArrayList<>();
        layers.add(rect("Details box", 3, top, w - 6, rows.size() * 4.6 + 1.2, SOFT, 1.5));
        for (int i = 0; i < rows.size(); i++) {
            double y = top + 0.8 + i * 4.6;
            layers.add(label(rows.get(i), 5, y, 16, 4.2));
            layers.add(field(rows.get(i).label(), rows.get(i).field(), 21, y, w - 26, 4.2, 6.5, INK, true, "LEFT"));
        }
        return layers;
    }

    private static List<Layer> sideRows(double top, double w, List<Row> rows) {
        List<Layer> layers = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            double y = top + i * 4.8;
            layers.add(label(rows.get(i), 30, y, 16, 4.4));
            layers.add(field(rows.get(i).label(), rows.get(i).field(), 47, y, w - 50, 4.4, 6.5, INK, true, "LEFT"));
        }
        return layers;
    }

    // =====================================================================

    private static int counter;

    private static synchronized String id() {
        return "L" + (++counter);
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

    static Layer photo(String name, double x, double y, double w, double h, String shape, double radius) {
        return new Layer(id(), Type.PHOTO, name, x, y, w, h, null, null, null, NAVY, 0.4, radius, 0, null, false, null,
                shape, false, false);
    }

    static Layer image(Type type, String name, double x, double y, double w, double h) {
        return new Layer(id(), type, name, x, y, w, h, null, null, null, null, 0, 0, 0, null, false, null, null,
                false, false);
    }
}
