package com.schoolmanagement.people.idcard;

import com.schoolmanagement.people.idcard.CardLayout.Field;
import com.schoolmanagement.people.idcard.CardLayout.Layer;
import com.schoolmanagement.people.idcard.CardLayout.Type;

import java.util.ArrayList;
import java.util.List;

/**
 * Twenty ready card templates for the free designer (owner, 2026-12-11: "keep some 20 templates"), twelve standing
 * and eight lying flat. Each is drawn in the school's own colour with a second colour to go with it, with the photo,
 * the name, the class (or a staff member's designation) and the usual details; staff templates also carry the QR code
 * where there is room. Everything is placed by hand afterwards in the designer.
 */
public final class StarterTemplates {

    private StarterTemplates() {
    }

    /** One template in the gallery: its id, its name, and whether it stands or lies flat. */
    public record Template(String id, String name, boolean sideways) {
    }

    static final List<Template> ALL = List.of(
            new Template("T01", "Top colour band", false), new Template("T02", "Bold header, gold line", false),
            new Template("T03", "Side stripe", false), new Template("T04", "Round photo", false),
            new Template("T05", "Corner shapes", false), new Template("T06", "Two-colour split", false),
            new Template("T07", "Framed border", false), new Template("T08", "Bottom band", false),
            new Template("T09", "Big name", false), new Template("T10", "Diagonal stripe", false),
            new Template("T11", "Circle pattern", false), new Template("T12", "Simple white", false),
            new Template("T13", "Left colour panel", true), new Template("T14", "Top band, lying flat", true),
            new Template("T15", "Photo on the right", true), new Template("T16", "Round photo, lying flat", true),
            new Template("T17", "Corner shapes, lying flat", true), new Template("T18", "Split colours, lying flat", true),
            new Template("T19", "Framed border, lying flat", true), new Template("T20", "Simple white, lying flat", true));

    private static final String INK = "#111827";
    private static final String MUTED = "#4B5563";
    private static final String WHITE = "#FFFFFF";
    private static final String GOLD = "#F2B705";

    /** Whether this is one of the templates. */
    static boolean known(String id) {
        return ALL.stream().anyMatch(t -> t.id().equals(id));
    }

    /** The template drawn for this kind of card, in the school's colour. */
    static CardLayout layout(String id, BuiltInDesigns.Kind kind, String colour) {
        boolean staff = kind == BuiltInDesigns.Kind.STAFF;
        String c = colour == null || colour.isBlank() ? "#0D2B54" : colour;
        Template t = ALL.stream().filter(x -> x.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No such template"));
        return t.sideways() ? sideways(id, staff, c) : upright(id, staff, c);
    }

    // =====================================================================
    // Standing: 53.98 x 85.6 mm

    private static CardLayout upright(String id, boolean staff, String c) {
        double w = CardLayout.SHORT;
        double h = CardLayout.LONG;
        List<Layer> f = new ArrayList<>();
        String back = WHITE;
        switch (id) {
            case "T01" -> { // Top colour band
                f.add(BuiltInDesigns.rect("Band", 0, 0, w, 20, c, 0));
                header(f, w, 0, WHITE, true);
                photo(f, (w - 24) / 2, 24, 24, 29, c, false);
                nameBlock(f, w, 56, c, staff);
                details(f, staff, 4, 68, w - 8);
                foot(f, w, h, c, staff, false);
            }
            case "T02" -> { // Bold header with a gold line
                f.add(BuiltInDesigns.rect("Band", 0, 0, w, 24, c, 0));
                f.add(BuiltInDesigns.rect("Gold line", 0, 24, w, 1.6, GOLD, 0));
                header(f, w, 2, WHITE, true);
                photo(f, (w - 24) / 2, 29, 24, 28, GOLD, false);
                nameBlock(f, w, 59, c, staff);
                details(f, staff, 4, 70, w - 8);
                foot(f, w, h, c, staff, false);
            }
            case "T03" -> { // Side stripe
                f.add(BuiltInDesigns.rect("Stripe", 0, 0, 6, h, c, 0));
                f.add(BuiltInDesigns.rect("Thin stripe", 7, 0, 1.2, h, GOLD, 0));
                headerOn(f, 10, w - 10, 3, c);
                photo(f, 10 + (w - 10 - 24) / 2, 22, 24, 29, c, false);
                nameBlock(f, w + 10, 54, c, staff, 10, w - 13);
                details(f, staff, 12, 67, w - 15);
                foot(f, w, h, c, staff, false);
            }
            case "T04" -> { // Round photo
                f.add(BuiltInDesigns.rect("Band", 0, 0, w, 30, c, 0));
                header(f, w, 0, WHITE, true);
                photo(f, (w - 28) / 2, 18, 28, 28, WHITE, true);
                nameBlock(f, w, 49, c, staff);
                details(f, staff, 4, 61, w - 8);
                foot(f, w, h, c, staff, false);
            }
            case "T05" -> { // Corner shapes
                f.add(rotated(BuiltInDesigns.rect("Corner", -12, -14, 40, 26, c, 0), -18));
                f.add(rotated(BuiltInDesigns.rect("Corner 2", w - 24, h - 10, 40, 26, c, 0), -18));
                f.add(circle("Dot", w - 14, 4, 8, GOLD));
                headerOn(f, 4, w - 8, 10, c);
                photo(f, (w - 24) / 2, 28, 24, 28, c, false);
                nameBlock(f, w, 58, c, staff);
                details(f, staff, 4, 70, w - 8);
                foot(f, w, h, c, staff, false);
            }
            case "T06" -> { // Two-colour split
                f.add(BuiltInDesigns.rect("Top half", 0, 0, w, 42, c, 0));
                f.add(BuiltInDesigns.rect("Gold line", 0, 42, w, 1.2, GOLD, 0));
                header(f, w, 0, WHITE, true);
                photo(f, (w - 24) / 2, 20, 24, 28, WHITE, false);
                nameBlock(f, w, 51, c, staff);
                details(f, staff, 4, 63, w - 8);
                foot(f, w, h, c, staff, false);
            }
            case "T07" -> { // Framed border
                f.add(frame("Frame", 1.5, 1.5, w - 3, h - 3, c, 0.8));
                f.add(frame("Inner frame", 3, 3, w - 6, h - 6, GOLD, 0.3));
                headerOn(f, 5, w - 10, 6, c);
                photo(f, (w - 24) / 2, 22, 24, 29, c, false);
                nameBlock(f, w, 54, c, staff);
                details(f, staff, 6, 66, w - 12);
                foot(f, w, h, c, staff, false);
            }
            case "T08" -> { // Bottom band
                headerOn(f, 4, w - 8, 4, c);
                f.add(BuiltInDesigns.rect("Line", 4, 21, w - 8, 0.6, c, 0));
                photo(f, (w - 22) / 2, 23, 22, 26, c, false);
                nameBlock(f, w, 50, c, staff);
                details(f, staff, 4, 61, w - 8);
                f.add(BuiltInDesigns.rect("Bottom band", 0, h - 7, w, 7, c, 0));
                f.add(BuiltInDesigns.field("Session", Field.SESSION, 3, h - 6, w - 6, 5, 6.5, WHITE, true, "CENTER"));
            }
            case "T09" -> { // Big name
                f.add(BuiltInDesigns.rect("Band", 0, 0, w, 16, c, 0));
                header(f, w, -2, WHITE, false);
                photo(f, 4, 20, 20, 24, c, false);
                f.add(BuiltInDesigns.field("Name", Field.NAME, 26, 21, w - 29, 14, 13, c, true, "LEFT"));
                f.add(subtitle(staff, 26, 36, w - 29, MUTED, "LEFT"));
                details(f, staff, 4, 50, w - 8);
                foot(f, w, h, c, staff, true);
            }
            case "T10" -> { // Diagonal stripe
                f.add(rotated(BuiltInDesigns.rect("Diagonal", -10, 8, 80, 12, c, 0), -15));
                f.add(rotated(BuiltInDesigns.rect("Diagonal line", -10, 21, 80, 1.4, GOLD, 0), -15));
                headerOn(f, 4, w - 8, 2, c);
                photo(f, (w - 24) / 2, 27, 24, 28, c, false);
                nameBlock(f, w, 57, c, staff);
                details(f, staff, 4, 69, w - 8);
                foot(f, w, h, c, staff, false);
            }
            case "T11" -> { // Circle pattern
                back = "#F8FAFC";
                f.add(circle("Circle 1", -10, -10, 30, c));
                f.add(circle("Circle 2", w - 16, -6, 22, GOLD));
                f.add(circle("Circle 3", w - 12, h - 18, 26, c));
                headerOn(f, 4, w - 8, 12, c);
                photo(f, (w - 24) / 2, 31, 24, 25, c, true);
                nameBlock(f, w, 58, c, staff);
                details(f, staff, 4, 70, w - 8);
            }
            default -> { // T12 Simple white
                headerOn(f, 4, w - 8, 4, c);
                photo(f, (w - 24) / 2, 22, 24, 29, MUTED, false);
                nameBlock(f, w, 54, INK, staff);
                details(f, staff, 4, 66, w - 8);
                foot(f, w, h, c, staff, false);
            }
        }
        return new CardLayout(w, h, 3, back, f, null, "NOTO_SANS");
    }

    // =====================================================================
    // Lying flat: 85.6 x 53.98 mm

    private static CardLayout sideways(String id, boolean staff, String c) {
        double w = CardLayout.LONG;
        double h = CardLayout.SHORT;
        List<Layer> f = new ArrayList<>();
        switch (id) {
            case "T13" -> { // Left colour panel
                f.add(BuiltInDesigns.rect("Panel", 0, 0, 30, h, c, 0));
                photo(f, 4, 12, 22, 27, WHITE, false);
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 10, 2, 10, 9));
                schoolName(f, 33, 3, w - 36, c, "LEFT");
                person(f, staff, 33, 15, w - 36, c);
                sdetails(f, staff, 33, 28, w - 36);
            }
            case "T14" -> { // Top band
                f.add(BuiltInDesigns.rect("Band", 0, 0, w, 13, c, 0));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 3, 1.5, 10, 10));
                schoolName(f, 15, 2, w - 18, WHITE, "LEFT");
                photo(f, 4, 16, 22, 27, c, false);
                person(f, staff, 30, 16, w - 33, c);
                sdetails(f, staff, 30, 29, w - 33);
            }
            case "T15" -> { // Photo on the right
                f.add(BuiltInDesigns.rect("Band", 0, 0, w, 12, c, 0));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", w - 13, 1.5, 10, 9));
                schoolName(f, 3, 2, w - 18, WHITE, "LEFT");
                photo(f, w - 25, 14, 20, 24, c, false);
                person(f, staff, 4, 15, w - 33, c);
                sdetails(f, staff, 4, 28, w - 33);
            }
            case "T16" -> { // Round photo
                f.add(BuiltInDesigns.rect("Band", 0, 0, w, 14, c, 0));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", w - 13, 2, 10, 10));
                schoolName(f, 30, 2, w - 45, WHITE, "LEFT");
                photo(f, 4, 6, 24, 24, WHITE, true);
                person(f, staff, 30, 17, w - 33, c);
                sdetails(f, staff, 4, 33, w - 8);
            }
            case "T17" -> { // Corner shapes
                f.add(rotated(BuiltInDesigns.rect("Corner", -14, -14, 40, 24, c, 0), -20));
                f.add(rotated(BuiltInDesigns.rect("Corner 2", w - 22, h - 8, 40, 24, GOLD, 0), -20));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", w - 14, 3, 10, 10));
                schoolName(f, 24, 3, w - 40, c, "LEFT");
                photo(f, 4, 16, 22, 27, c, false);
                person(f, staff, 30, 16, w - 34, c);
                sdetails(f, staff, 30, 29, w - 34);
            }
            case "T18" -> { // Split colours
                f.add(BuiltInDesigns.rect("Left half", 0, 0, w * 0.4, h, c, 0));
                f.add(BuiltInDesigns.rect("Gold edge", w * 0.4, 0, 1.2, h, GOLD, 0));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 4, 3, 9, 9));
                photo(f, (w * 0.4 - 22) / 2, 14, 22, 27, WHITE, false);
                schoolName(f, w * 0.4 + 4, 3, w * 0.6 - 7, c, "LEFT");
                person(f, staff, w * 0.4 + 4, 15, w * 0.6 - 7, c);
                sdetails(f, staff, w * 0.4 + 4, 28, w * 0.6 - 7);
            }
            case "T19" -> { // Framed border
                f.add(frame("Frame", 1.5, 1.5, w - 3, h - 3, c, 0.8));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 5, 4, 9, 9));
                schoolName(f, 16, 4, w - 21, c, "LEFT");
                f.add(BuiltInDesigns.rect("Line", 5, 14, w - 10, 0.5, GOLD, 0));
                photo(f, 6, 17, 21, 26, c, false);
                person(f, staff, 30, 17, w - 35, c);
                sdetails(f, staff, 30, 30, w - 35);
            }
            default -> { // T20 Simple white
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 4, 3, 10, 10));
                schoolName(f, 16, 4, w - 20, c, "LEFT");
                photo(f, 4, 16, 22, 27, MUTED, false);
                person(f, staff, 30, 16, w - 34, INK);
                sdetails(f, staff, 30, 29, w - 34);
            }
        }
        if (staff) {
            f.add(qr(w - 15, h - 15, 12));
        }
        return new CardLayout(w, h, 3, WHITE, f, null, "NOTO_SANS");
    }

    // =====================================================================
    // Parts

    /** The logo, the school's name, the card's title and the session, across the top. */
    private static void header(List<Layer> f, double w, double top, String ink, boolean title) {
        f.add(BuiltInDesigns.image(Type.LOGO, "Logo", w - 14, top + 3, 11, 11));
        f.add(BuiltInDesigns.field("School name", Field.SCHOOL_NAME, 3, top + 3, w - 18, 8, 8.5, ink, true, "LEFT"));
        if (title) {
            f.add(BuiltInDesigns.text("Card title", "IDENTITY CARD", 3, top + 11.5, w - 18, 4, 5.5, ink, true, "LEFT"));
        }
        f.add(BuiltInDesigns.field("Session", Field.SESSION, 3, top + 15, w - 18, 4, 5.5, ink, false, "LEFT"));
    }

    /** The logo centred, and the school's name under it, on a white card. */
    private static void headerOn(List<Layer> f, double x, double w, double top, String colour) {
        f.add(BuiltInDesigns.image(Type.LOGO, "Logo", x + (w - 10) / 2, top, 10, 10));
        f.add(BuiltInDesigns.field("School name", Field.SCHOOL_NAME, x, top + 10.5, w, 6, 8, colour, true, "CENTER"));
    }

    private static void schoolName(List<Layer> f, double x, double y, double w, String colour, String align) {
        f.add(BuiltInDesigns.field("School name", Field.SCHOOL_NAME, x, y, w, 8, 8.5, colour, true, align));
    }

    private static void photo(List<Layer> f, double x, double y, double w, double h, String border, boolean round) {
        f.add(new Layer("photo", Type.PHOTO, "Photo", x, y, w, h, null, null, null, border, 0.6, round ? 0 : 2.5, 0, null,
                false, null, round ? "CIRCLE" : "RECT", false, false));
    }

    private static void nameBlock(List<Layer> f, double w, double y, String colour, boolean staff) {
        nameBlock(f, w, y, colour, staff, 3, w - 6);
    }

    private static void nameBlock(List<Layer> f, double ignored, double y, String colour, boolean staff, double x, double width) {
        f.add(BuiltInDesigns.field("Name", Field.NAME, x, y, width, 6.5, 10.5, INK, true, "CENTER"));
        f.add(subtitle(staff, x, y + 6.5, width, colour, "CENTER"));
    }

    /** The name and the class or designation, left aligned, for a card lying flat. */
    private static void person(List<Layer> f, boolean staff, double x, double y, double w, String colour) {
        f.add(BuiltInDesigns.field("Name", Field.NAME, x, y, w, 7, 11, INK, true, "LEFT"));
        f.add(subtitle(staff, x, y + 7, w, colour, "LEFT"));
    }

    private static Layer subtitle(boolean staff, double x, double y, double w, String colour, String align) {
        return staff
                ? BuiltInDesigns.field("Designation", Field.DESIGNATION, x, y, w, 4.5, 7.5, colour, true, align)
                : BuiltInDesigns.field("Class", Field.CLASS_SECTION, x, y, w, 4.5, 7.5, colour, true, align);
    }

    /** A card lying flat: all four staff details, kept clear of the QR code at the bottom right. */
    private static void sdetails(List<Layer> f, boolean staff, double x, double y, double w) {
        rows(f, staff
                ? List.of(Field.EMPLOYEE_ID, Field.DEPARTMENT, Field.BLOOD_GROUP, Field.VALID_TILL)
                : List.of(Field.ROLL_NUMBER, Field.BLOOD_GROUP, Field.VALID_TILL),
                x, y, staff ? Math.min(w, CardLayout.LONG - 17 - x) : w);
    }

    /** A standing card: three details, so a staff card fits as well as a student's (the QR code is a tap away in Add). */
    private static void details(List<Layer> f, boolean staff, double x, double y, double w) {
        rows(f, staff
                ? List.of(Field.EMPLOYEE_ID, Field.DEPARTMENT, Field.BLOOD_GROUP)
                : List.of(Field.ROLL_NUMBER, Field.BLOOD_GROUP, Field.VALID_TILL), x, y, w);
    }

    /** The details, as label and value rows. */
    private static void rows(List<Layer> f, List<Field> rows, double x, double y, double w) {
        double rowH = 4.4;
        for (int i = 0; i < rows.size(); i++) {
            Field field = rows.get(i);
            double top = y + i * rowH;
            f.add(new Layer("l" + i, Type.TEXT, label(field) + " label", x, top, 18, rowH, label(field).toUpperCase(),
                    field, null, null, 0, 0, 5.5, MUTED, true, "LEFT", null, false, false));
            f.add(BuiltInDesigns.field(label(field), field, x + 19, top, w - 19, rowH, 6.5, INK, true, "LEFT"));
        }
    }

    private static String label(Field field) {
        return switch (field) {
            case EMPLOYEE_ID -> "Emp ID";
            case DEPARTMENT -> "Dept";
            case BLOOD_GROUP -> "Blood";
            case VALID_TILL -> "Valid till";
            case ROLL_NUMBER -> "Roll no";
            default -> field.name();
        };
    }

    /** The principal's signature at the foot; a staff card's QR code where there is room. */
    private static void foot(List<Layer> f, double w, double h, String colour, boolean staff, boolean low) {
        double y = low ? h - 14 : h - 12.5;
        f.add(BuiltInDesigns.image(Type.SIGNATURE, "Signature", w - 22, y, 18, 7));
        f.add(BuiltInDesigns.text("Principal", "Principal", w - 22, y + 7, 18, 3.5, 5.5, colour, true, "CENTER"));
    }

    private static Layer qr(double x, double y, double size) {
        return new Layer("qr", Type.QR, "QR code", x, y, size, size, null, null, null, null, 0, 0, 0, null, false, null,
                null, false, false);
    }

    private static Layer circle(String name, double x, double y, double d, String fill) {
        return new Layer("c" + name, Type.CIRCLE, name, x, y, d, d, null, null, fill, null, 0, 0, 0, null, false, null,
                null, false, false);
    }

    private static Layer frame(String name, double x, double y, double w, double h, String stroke, double width) {
        return new Layer("f" + name, Type.RECT, name, x, y, w, h, null, null, null, stroke, width, 2, 0, null, false, null,
                null, false, false);
    }

    private static Layer rotated(Layer l, double degrees) {
        return new Layer(l.id(), l.type(), l.name(), l.x(), l.y(), l.w(), l.h(), l.text(), l.field(), l.fill(), l.stroke(),
                l.strokeWidth(), l.radius(), l.size(), l.color(), l.bold(), l.align(), l.shape(), l.hidden(), l.locked(),
                degrees, false, false, null, null);
    }
}
