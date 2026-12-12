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

        /** The template's own colours, to start a card made from it (owner, 2026-12-12). */
        @com.fasterxml.jackson.annotation.JsonProperty("mainColour")
        public String mainColour() {
            return THEMES.containsKey(id) ? THEMES.get(id).main() : "#0D2B54";
        }

        @com.fasterxml.jackson.annotation.JsonProperty("secondColour")
        public String secondColour() {
            return THEMES.containsKey(id) ? THEMES.get(id).accent() : GOLD;
        }
    }

    /**
     * A card made from a template, edited with the same options as a ready-made design (owner, 2026-12-12): its
     * colours, its details (three on a standing card, four lying flat), a round or square photo, and a back side.
     * Null details or photo shape: as the template has them.
     */
    private record Choices(List<Field> details, Boolean round, boolean back) {
        static final Choices NONE = new Choices(null, null, false);

        List<Field> rows(boolean staff, int max) {
            if (details == null || details.isEmpty()) {
                return staff
                        ? (max >= 4 ? List.of(Field.EMPLOYEE_ID, Field.DEPARTMENT, Field.BLOOD_GROUP, Field.VALID_TILL)
                                : List.of(Field.EMPLOYEE_ID, Field.DEPARTMENT, Field.BLOOD_GROUP))
                        : List.of(Field.ROLL_NUMBER, Field.BLOOD_GROUP, Field.VALID_TILL);
            }
            return details.stream().limit(max).toList();
        }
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

    /**
     * Each template's own theme (owner, 2026-12-11: "keep different themes"): a main colour, a second colour, the
     * card's background and its font. The two "Simple white" templates take the school's own colour instead.
     */
    private record Theme(String main, String accent, String background, String font) {
    }

    private static final java.util.Map<String, Theme> THEMES = java.util.Map.ofEntries(
            java.util.Map.entry("T01", new Theme("#0D2B54", "#F2B705", "#FFFFFF", "NOTO_SANS")),   // navy and gold
            java.util.Map.entry("T02", new Theme("#7A1F2B", "#D4A017", "#FFFBF2", "NOTO_SERIF")),  // maroon and old gold
            java.util.Map.entry("T03", new Theme("#1F5E3B", "#9BC53D", "#F6FBF4", "NOTO_SANS")),   // forest and lime
            java.util.Map.entry("T04", new Theme("#1E40AF", "#60A5FA", "#F5F8FF", "NOTO_SANS")),   // royal and sky blue
            java.util.Map.entry("T05", new Theme("#0F766E", "#F97362", "#F3FBFA", "NOTO_SANS")),   // teal and coral
            java.util.Map.entry("T06", new Theme("#5B2A86", "#E879B9", "#FBF7FE", "NOTO_SANS")),   // plum and pink
            java.util.Map.entry("T07", new Theme("#1F2937", "#C9A227", "#FFFDF7", "NOTO_SERIF")),  // charcoal and gold
            java.util.Map.entry("T08", new Theme("#C2410C", "#15803D", "#FFF8F1", "NOTO_SANS")),   // saffron and green
            java.util.Map.entry("T09", new Theme("#B91C1C", "#374151", "#FFFFFF", "NOTO_SANS")),   // crimson and grey
            java.util.Map.entry("T10", new Theme("#3730A3", "#F59E0B", "#F7F7FF", "NOTO_SANS")),   // indigo and amber
            java.util.Map.entry("T11", new Theme("#0E7490", "#FACC15", "#F2FBFD", "NOTO_SANS")),   // ocean and sun
            java.util.Map.entry("T13", new Theme("#14532D", "#EAB308", "#FFFFFF", "NOTO_SANS")),   // deep green and gold
            java.util.Map.entry("T14", new Theme("#9F1239", "#FDA4AF", "#FFF7F8", "NOTO_SANS")),   // rose
            java.util.Map.entry("T15", new Theme("#1D4ED8", "#F97316", "#FFFFFF", "NOTO_SANS")),   // blue and orange
            java.util.Map.entry("T16", new Theme("#6D28D9", "#22D3EE", "#FAF7FF", "NOTO_SANS")),   // violet and aqua
            java.util.Map.entry("T17", new Theme("#047857", "#FB923C", "#F4FBF8", "NOTO_SANS")),   // emerald and peach
            java.util.Map.entry("T18", new Theme("#7C2D12", "#FBBF24", "#FFFBF5", "NOTO_SERIF")),  // brown and honey
            java.util.Map.entry("T19", new Theme("#111827", "#DC2626", "#FFFFFF", "NOTO_SANS")));  // black and red

    /** The template drawn for this kind of card, in its own theme (the simple ones in the school's colour). */
    static CardLayout layout(String id, BuiltInDesigns.Kind kind, String colour) {
        boolean staff = kind == BuiltInDesigns.Kind.STAFF;
        String school = colour == null || colour.isBlank() ? "#0D2B54" : colour;
        Template t = ALL.stream().filter(x -> x.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No such template"));
        Theme theme = THEMES.getOrDefault(id, new Theme(school, GOLD, WHITE, "NOTO_SANS"));
        return t.sideways() ? sideways(id, staff, theme, Choices.NONE) : upright(id, staff, theme, Choices.NONE);
    }

    /** A card made from a template, drawn in the style's own colours, details, photo shape and back side. */
    static CardLayout layout(String id, BuiltInDesigns.Kind kind, IdCardStyleOptions o) {
        boolean staff = kind == BuiltInDesigns.Kind.STAFF;
        Template t = ALL.stream().filter(x -> x.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No such template"));
        Theme own = THEMES.getOrDefault(id, new Theme(o.mainColour(), GOLD, WHITE, "NOTO_SANS"));
        Theme theme = new Theme(o.mainColour(), o.secondColour(), own.background(), own.font());
        List<Field> details = new ArrayList<>();
        for (String d : o.details()) {
            try {
                Field field = Field.valueOf(d);
                // The class (or designation) is on the pill and the name stands alone: not detail rows.
                if (field != Field.CLASS_SECTION && field != Field.NAME && field != Field.DESIGNATION) {
                    details.add(field);
                }
            } catch (IllegalArgumentException ignored) {
                // A detail with no place on a drawn card.
            }
        }
        Boolean round = "ROUND".equals(o.photoShape()) ? Boolean.TRUE : "SQUARE".equals(o.photoShape()) ? Boolean.FALSE : null;
        Choices choices = new Choices(details, round, Boolean.TRUE.equals(o.back()));
        CardLayout front = t.sideways() ? sideways(id, staff, theme, choices) : upright(id, staff, theme, choices);
        if (!choices.back()) {
            return front;
        }
        BuiltInDesigns.Style style = new BuiltInDesigns.Style(theme.main(), theme.accent(), false,
                details.stream().map(Field::name).toList(), true, Boolean.TRUE.equals(round), false);
        List<Layer> back = t.sideways()
                ? BuiltInDesigns.sidewaysBack(front.widthMm(), front.heightMm(), staff, style)
                : BuiltInDesigns.uprightBack(front.widthMm(), staff, style);
        return new CardLayout(front.widthMm(), front.heightMm(), front.cornerMm(), front.background(), front.front(), back, front.font());
    }

    // =====================================================================
    // Standing: 53.98 x 85.6 mm (owner, 2026-12-11: "well designed, attractive")

    private static CardLayout upright(String id, boolean staff, Theme theme, Choices choices) {
        String c = theme.main();
        String a = theme.accent();
        String soft = tint(c, 0.9);
        double w = CardLayout.SHORT;
        double h = CardLayout.LONG;
        List<Layer> f = new ArrayList<>();
        boolean round = false;
        double photoY = 22;
        switch (id) {
            case "T01" -> { // A curved header
                f.add(circ("Curve", (w - 120) / 2, 24 - 120, 120, c));
                logoName(f, 0, 2.5, w, WHITE, true);
            }
            case "T02" -> { // Two layered curves
                f.add(circ("Back curve", -30, 28 - 130, 130, a));
                f.add(circ("Front curve", -40, 25 - 130, 130, c));
                logoName(f, 0, 2.5, w, WHITE, true);
            }
            case "T03" -> { // An angled header with a stripe
                f.add(rot(box("Angle", -10, -18, 80, 38, c, 0), -12));
                f.add(rot(box("Stripe", -10, 21, 80, 1.6, a, 0), -12));
                logoName(f, 0, 2, w, WHITE, true);
            }
            case "T04" -> { // A band with a sun in the corner
                f.add(box("Band", 0, 0, w, 20, c, 0));
                f.add(circ("Sun", w - 20, -14, 32, a));
                f.add(circ("Small sun", w - 30, 12, 6, tint(a, 0.4)));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 3, 3, 10, 10));
                f.add(BuiltInDesigns.field("School name", Field.SCHOOL_NAME, 14.5, 3, w - 27, 10, 8, WHITE, true, "LEFT"));
                round = true;
            }
            case "T05" -> { // Diamonds in the corners
                f.add(rot(box("Corner", -12, -12, 26, 26, c, 2), 45));
                f.add(rot(box("Corner accent", 6, -10, 12, 12, a, 1.5), 45));
                f.add(rot(box("Low corner", w - 14, h - 14, 26, 26, c, 2), 45));
                logoName(f, 0, 3, w, c, true);
            }
            case "T06" -> { // A split card with an angled edge
                f.add(box("Top", 0, 0, w, 30, c, 0));
                f.add(rot(box("Edge", -8, 24, 72, 14, c, 0), -8));
                f.add(rot(box("Edge line", -8, 37.5, 72, 1.4, a, 0), -8));
                logoName(f, 0, 2.5, w, WHITE, true);
                photoY = 18;
            }
            case "T07" -> { // An elegant double frame
                f.add(frameRect("Frame", 1.6, 1.6, w - 3.2, h - 3.2, c, 0.9, 2.2));
                f.add(frameRect("Inner frame", 3.2, 3.2, w - 6.4, h - 6.4, a, 0.35, 1.6));
                logoName(f, 4, 5, w - 8, c, true);
                f.add(rot(box("Ornament", w / 2 - 1.1, 21.4, 2.2, 2.2, a, 0), 45));
            }
            case "T08" -> { // An arch behind the photo
                f.add(box("Band", 0, 0, w, 16, c, 0));
                f.add(circ("Arch", (w - 44) / 2, 17, 44, soft));
                logoName(f, 0, 1.5, w, WHITE, false);
                round = true;
                photoY = 18;
            }
            case "T09" -> { // A side band with the school's name along it
                f.add(box("Side band", 0, 0, 9, h, c, 0));
                f.add(box("Side line", 9, 0, 1.2, h, a, 0));
                f.add(rot(BuiltInDesigns.field("School name", Field.SCHOOL_NAME, -33, h / 2 - 3.5, 75, 7, 8, WHITE, true, "CENTER"), -90));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 10 + (w - 10 - 12) / 2, 4, 12, 12));
                return finish(f, w, h, theme, staff, c, a, soft, 10, 20, false, choices);
            }
            case "T10" -> { // Waves of colour, top and bottom
                f.add(circ("Wave 1", -26, -36, 60, c));
                f.add(circ("Wave 2", 12, -44, 60, tint(c, 0.25)));
                f.add(circ("Wave 3", w - 16, -14, 26, a));
                logoName(f, 0, 2.5, w, WHITE, false);
            }
            case "T11" -> { // Bubbles
                f.add(circ("Bubble 1", -14, -14, 34, c));
                f.add(circ("Bubble 2", w - 22, -10, 30, a));
                f.add(circ("Bubble 3", 3, 20, 8, tint(c, 0.5)));
                f.add(circ("Bubble 4", w - 9, 30, 7, tint(a, 0.5)));
                logoName(f, 0, 9, w, c, false);
                round = true;
                photoY = 24;
            }
            default -> { // T12 Simple and white
                f.add(box("Top line", 0, 0, w, 2.2, c, 0));
                logoName(f, 0, 4.5, w, c, true);
                f.add(box("Rule", w / 2 - 10, 21, 20, 0.6, a, 0));
            }
        }
        return finish(f, w, h, theme, staff, c, a, soft, 0, photoY, round, choices);
    }

    /** The photo in its frame, the name, the class pill, the details box with the signature, and the footer band. */
    private static CardLayout finish(List<Layer> f, double w, double h, Theme theme, boolean staff, String c, String a,
                                     String soft, double left, double photoY, boolean templateRound, Choices choices) {
        boolean round = choices.round() == null ? templateRound : choices.round();
        double inner = w - left;
        double cx = left + inner / 2;
        photoFramed(f, cx - 12, photoY, 24, 28, a, round);
        double nameY = photoY + 30;
        f.add(BuiltInDesigns.field("Name", Field.NAME, left + 3, nameY, inner - 6, 6.5, 11, c, true, "CENTER"));
        pill(f, staff, cx - 16, nameY + 6.8, 32, c);
        double boxTop = nameY + 12.8;
        // The signature sits beside the details where there is room for both (not beside a side band).
        detailsBox(f, choices.rows(staff, 3), left + 3.5, boxTop, inner - 7, soft, left == 0);
        f.add(box("Footer", 0, h - 5, w, 5, c, 0));
        f.add(BuiltInDesigns.field("Session", Field.SESSION, 3, h - 4.6, w - 6, 4.2, 6, WHITE, true, "CENTER"));
        return new CardLayout(w, h, 3, theme.background(), f, null, theme.font());
    }

    // =====================================================================
    // Lying flat: 85.6 x 53.98 mm

    private static CardLayout sideways(String id, boolean staff, Theme theme, Choices choices) {
        String c = theme.main();
        String a = theme.accent();
        String soft = tint(c, 0.9);
        double w = CardLayout.LONG;
        double h = CardLayout.SHORT;
        List<Layer> f = new ArrayList<>();
        double photoX = 5;
        boolean round = false;
        double textX = 31;
        switch (id) {
            case "T13" -> { // A curved colour panel on the left
                f.add(circ("Panel edge", -64, -24, 96, tint(a, 0.2)));
                f.add(circ("Panel top", -62, -22, 92, c));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 9, 2.5, 9, 9));
                schoolName(f, textX, 3, w - textX - 4, c, "LEFT");
            }
            case "T14" -> { // A wave across the top
                f.add(circ("Wave", (w - 220) / 2, 15 - 220, 220, c));
                f.add(box("Wave line", 0, 15.5, w, 0, a, 0));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 4, 2, 10, 10));
                schoolName(f, 16, 3, w - 20, WHITE, "LEFT");
            }
            case "T15" -> { // Angled blocks on the right, the photo there too
                f.add(rot(box("Block", w - 34, -14, 34, 80, c, 0), 14));
                f.add(rot(box("Block line", w - 37, -14, 1.6, 80, a, 0), 14));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 4, 3, 9, 9));
                schoolName(f, 15, 4, w - 46, c, "LEFT");
                photoX = w - 27;
                textX = 5;
            }
            case "T16" -> { // A band and a round photo with a ring
                f.add(box("Band", 0, 0, w, 14, c, 0));
                f.add(circ("Sun", w - 16, -10, 24, a));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 31, 2.5, 9, 9));
                schoolName(f, 42, 3, w - 60, WHITE, "LEFT");
                round = true;
            }
            case "T17" -> { // Diamonds in the corners
                f.add(rot(box("Corner", -12, -12, 26, 26, c, 2), 45));
                f.add(rot(box("Corner accent", 8, -11, 12, 12, a, 1.5), 45));
                f.add(rot(box("Low corner", w - 14, h - 14, 26, 26, c, 2), 45));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", w - 14, 3, 10, 10));
                schoolName(f, 26, 4, w - 42, c, "LEFT");
            }
            case "T18" -> { // A split card with an angled divider
                f.add(box("Left", 0, 0, 26, h, c, 0));
                f.add(rot(box("Divider", 18, -6, 14, 70, c, 0), 10));
                f.add(rot(box("Divider line", 29.5, -6, 1.4, 70, a, 0), 10));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 9, 2.5, 9, 9));
                schoolName(f, 34, 3, w - 37, c, "LEFT");
                textX = 34;
            }
            case "T19" -> { // An elegant double frame
                f.add(frameRect("Frame", 1.6, 1.6, w - 3.2, h - 3.2, c, 0.9, 2.2));
                f.add(frameRect("Inner frame", 3.2, 3.2, w - 6.4, h - 6.4, a, 0.35, 1.6));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 6, 4.5, 9, 9));
                schoolName(f, 17, 5, w - 23, c, "LEFT");
                f.add(box("Rule", 17, 12.6, 28, 0.5, a, 0));
            }
            default -> { // T20 Simple and white
                f.add(box("Left line", 0, 0, 2.2, h, c, 0));
                f.add(BuiltInDesigns.image(Type.LOGO, "Logo", 5, 3, 9, 9));
                schoolName(f, 16, 4, w - 20, c, "LEFT");
            }
        }
        if (choices.round() != null) {
            round = choices.round();
        }
        photoFramed(f, photoX, 14.5, 21, 26, a, round);
        f.add(BuiltInDesigns.field("Name", Field.NAME, textX, 15, w - textX - 30 + (textX < 10 ? 0 : 26), 7, 11.5, c, true, "LEFT"));
        pill(f, staff, textX, 22.3, 30, c);
        double boxW = (textX < 10 ? w - 41 : w - textX - 4) - (staff ? 15 : 0);
        detailsBox(f, choices.rows(staff, 4), textX, 28.2, boxW, soft, false);
        if (staff) {
            f.add(qr(textX + boxW + 2, 29, 12));
        }
        f.add(box("Footer", 0, h - 4.5, w, 4.5, c, 0));
        f.add(BuiltInDesigns.field("Session", Field.SESSION, 3, h - 4.2, w - 6, 4, 5.8, WHITE, true, "RIGHT"));
        return new CardLayout(w, h, 3, theme.background(), f, null, theme.font());
    }

    // =====================================================================
    // Parts

    private static void schoolName(List<Layer> f, double x, double y, double w, String colour, String align) {
        f.add(BuiltInDesigns.field("School name", Field.SCHOOL_NAME, x, y, w, 8, 8.5, colour, true, align));
    }

    private static Layer subtitle(boolean staff, double x, double y, double w, String colour, String align) {
        return staff
                ? BuiltInDesigns.field("Designation", Field.DESIGNATION, x, y, w, 4.5, 7.5, colour, true, align)
                : BuiltInDesigns.field("Class", Field.CLASS_SECTION, x, y, w, 4.5, 7.5, colour, true, align);
    }

    /** The details, as label and value rows. */
    private static void rows(List<Layer> f, List<Field> rows, double x, double y, double w) {
        rows(f, rows, x, y, w, 4.4);
    }

    private static void rows(List<Layer> f, List<Field> rows, double x, double y, double w, double rowH) {
        rows(f, rows, x, y, w, rowH, 18);
    }

    /** Label and value rows, the labels {@code labelW} wide; values never narrower than 8 mm. */
    private static void rows(List<Layer> f, List<Field> rows, double x, double y, double w, double rowH, double labelW) {
        for (int i = 0; i < rows.size(); i++) {
            Field field = rows.get(i);
            double top = y + i * rowH;
            f.add(new Layer("l" + i, Type.TEXT, label(field) + " label", x, top, labelW, rowH, label(field).toUpperCase(),
                    field, null, null, 0, 0, 5.2, MUTED, true, "LEFT", null, false, false));
            f.add(BuiltInDesigns.field(label(field), field, x + labelW + 0.6, top, Math.max(8, w - labelW - 0.6), rowH, 6.5, INK,
                    true, "LEFT"));
        }
    }

    private static String label(Field field) {
        return switch (field) {
            case EMPLOYEE_ID -> "Emp ID";
            case DEPARTMENT -> "Dept";
            case BLOOD_GROUP -> "Blood";
            case VALID_TILL -> "Valid till";
            case ROLL_NUMBER -> "Roll no";
            // Every other detail by its printed name (2026-12-12: "DATE_OF_BIRTH" showed as it was spelled in code).
            default -> printed(field);
        };
    }

    private static String printed(Field field) {
        try {
            String label = IdCardTemplate.Field.valueOf(field.name()).label;
            return label.charAt(0) + label.substring(1).toLowerCase(java.util.Locale.ROOT);
        } catch (IllegalArgumentException e) {
            String words = field.name().replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
            return Character.toUpperCase(words.charAt(0)) + words.substring(1);
        }
    }

    private static Layer qr(double x, double y, double size) {
        return new Layer("qr", Type.QR, "QR code", x, y, size, size, null, null, null, null, 0, 0, 0, null, false, null,
                null, false, false);
    }

    private static Layer circle(String name, double x, double y, double d, String fill) {
        return new Layer("c" + name, Type.CIRCLE, name, x, y, d, d, null, null, fill, null, 0, 0, 0, null, false, null,
                null, false, false);
    }

    private static Layer rotated(Layer l, double degrees) {
        return new Layer(l.id(), l.type(), l.name(), l.x(), l.y(), l.w(), l.h(), l.text(), l.field(), l.fill(), l.stroke(),
                l.strokeWidth(), l.radius(), l.size(), l.color(), l.bold(), l.align(), l.shape(), l.hidden(), l.locked(),
                degrees, false, false, null, null);
    }

    // =====================================================================
    // Pieces for the attractive templates (2026-12-11)

    /** A colour mixed with white: 0 is the colour, 1 is white. */
    static String tint(String hex, double t) {
        java.awt.Color k = java.awt.Color.decode(hex);
        int r = (int) Math.round(k.getRed() + (255 - k.getRed()) * t);
        int g = (int) Math.round(k.getGreen() + (255 - k.getGreen()) * t);
        int b = (int) Math.round(k.getBlue() + (255 - k.getBlue()) * t);
        return String.format("#%02X%02X%02X", r, g, b);
    }

    private static Layer circ(String name, double x, double y, double d, String fill) {
        return circle(name, x, y, d, fill);
    }

    private static Layer box(String name, double x, double y, double w, double h, String fill, double radius) {
        return new Layer("b" + name + x + y, Type.RECT, name, x, y, w, Math.max(0.3, h), null, null, fill, null, 0, radius, 0,
                null, false, null, null, false, false);
    }

    private static Layer rot(Layer l, double degrees) {
        return rotated(l, degrees);
    }

    private static Layer frameRect(String name, double x, double y, double w, double h, String stroke, double width, double radius) {
        return new Layer("f" + name + x, Type.RECT, name, x, y, w, h, null, null, null, stroke, width, radius, 0, null, false,
                null, null, false, false);
    }

    /** The logo and the school's name centred at the top; the card's title under it when asked. */
    private static void logoName(List<Layer> f, double x, double top, double w, String ink, boolean title) {
        f.add(BuiltInDesigns.image(Type.LOGO, "Logo", x + (w - 10) / 2, top, 10, 10));
        f.add(BuiltInDesigns.field("School name", Field.SCHOOL_NAME, x + 3, top + 10.2, w - 6, 5.5, 8.5, ink, true, "CENTER"));
        if (title) {
            f.add(BuiltInDesigns.text("Card title", "IDENTITY CARD", x + 3, top + 15.4, w - 6, 3.2, 5, ink, true, "CENTER"));
        }
    }

    /** The photo with a soft shape in the second colour just behind it, and a white edge. */
    private static void photoFramed(List<Layer> f, double x, double y, double w, double h, String accent, boolean round) {
        if (round) {
            double d = Math.min(w, h) + 3;
            f.add(circ("Photo ring", x + (w - d) / 2, y + (h - d) / 2, d, accent));
            double s = Math.min(w, h);
            f.add(new Layer("photo", Type.PHOTO, "Photo", x + (w - s) / 2, y + (h - s) / 2, s, s, null, null, null, WHITE, 0.9, 0, 0,
                    null, false, null, "CIRCLE", false, false));
            return;
        }
        f.add(box("Photo shadow", x + 1.6, y + 1.6, w, h, accent, 2.8));
        f.add(new Layer("photo", Type.PHOTO, "Photo", x, y, w, h, null, null, null, WHITE, 0.9, 2.8, 0, null, false, null,
                "RECT", false, false));
    }

    /** The class (or a staff member's designation) in white on a coloured pill. */
    private static void pill(List<Layer> f, boolean staff, double x, double y, double w, String fill) {
        f.add(box("Pill", x, y, w, 4.8, fill, 2.4));
        f.add(subtitle(staff, x + 1, y + 0.2, w - 2, WHITE, "CENTER"));
    }

    /** The details on a soft tinted box; the principal's signature on its right on a standing card. */
    private static void detailsBox(List<Layer> f, List<Field> rows, double x, double y, double w, String soft, boolean signature) {
        double rowH = 4.1;
        double boxH = rows.size() * rowH + 2;
        f.add(box("Details box", x, y, w, boxH, soft, 1.6));
        double valueW = w - (signature ? 18.5 : 2);
        rows(f, rows, x + 1.6, y + 1, valueW - 1.6, rowH, 13);
        if (signature) {
            f.add(BuiltInDesigns.image(Type.SIGNATURE, "Signature", x + w - 18, y + 1.2, 16, 6.5));
            f.add(BuiltInDesigns.text("Principal", "Principal", x + w - 18, y + 7.8, 16, 3, 5, MUTED, true, "CENTER"));
        }
    }
}
