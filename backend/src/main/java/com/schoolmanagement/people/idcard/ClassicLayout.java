package com.schoolmanagement.people.idcard;

import com.schoolmanagement.people.idcard.CardLayout.Field;
import com.schoolmanagement.people.idcard.CardLayout.Layer;
import com.schoolmanagement.people.idcard.CardLayout.Type;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * Classic drawn item by item (owner, 2026-12-12: "make same as template"), so it opens in the same designer as the
 * templates: the band with the school's name and the logo on its white plate, the strip down the left with its two
 * curves and the session reading upwards, IDENTITY CARD, the photo, the name, the details with their colons, and the
 * principal. The same places and sizes as {@link IdCardPdf}'s own Classic, in millimetres. A card that has never
 * been opened in the designer keeps printing from IdCardPdf exactly as before.
 */
final class ClassicLayout {

    private static final double W = CardLayout.SHORT;
    private static final double H = CardLayout.LONG;
    private static final double PT = 25.4 / 72;
    private static final double HEADER = 48 * PT;
    private static final double LOGO = 34 * PT;
    private static final double STRIP = 14 * PT;
    private static final double CONTENT_LEFT = 22 * PT;
    private static final double RIGHT = 6 * PT;
    private static final double STAFF_STRIP = 20 * PT;
    private static final String INK = "#111827";
    private static final String HEADER_SOFT = "#D6E2F3";
    /** The curve's circles: as large as the designer allows, so their edge is nearly straight at the top. */
    private static final double CURVE = 299.8;

    private ClassicLayout() {
    }

    static CardLayout layout(BuiltInDesigns.Kind kind, IdCardTemplate design, String secondColour) {
        boolean staff = kind == BuiltInDesigns.Kind.STAFF;
        String brand = hex(design.brand());
        String accent = secondColour == null || secondColour.isBlank() ? hex(design.accent()) : secondColour;
        String accent2 = hex(design.accent2());
        String body = hex(design.body());
        boolean logoRight = design.logo() == IdCardTemplate.LogoPosition.HEADER_RIGHT;
        List<Layer> f = new ArrayList<>();

        // The strip down the left, widening towards the bottom, edged by the two curves. Each curve is the edge of a
        // large circle: the brand strip, the first curve, a thin gap, the second curve, then the card's own colour.
        double bodyH = H - HEADER;
        double fall = 6.35; // how much wider the strip is at the bottom (18 points)
        double r = CURVE / 2;
        double centreY = H - Math.sqrt(2 * r * fall - fall * fall);
        f.add(locked(BuiltInDesigns.rect("Strip", 0, HEADER, STRIP + fall + 3, bodyH, brand, 0)));
        f.add(curve("First curve", STRIP + 0.07, centreY, r, accent));
        f.add(curve("Curve gap", STRIP + 0.92, centreY, r, body));
        f.add(curve("Second curve", STRIP + 1.02, centreY, r, accent2));
        f.add(curve("Card colour", STRIP + 1.52, centreY, r, body));

        // The band, the logo on its white plate, the school's name, address and phone.
        f.add(locked(BuiltInDesigns.rect("Band", 0, 0, W, HEADER, brand, 0)));
        double plateX = logoRight ? W - 6 * PT - LOGO : 6 * PT;
        double plateY = (HEADER - LOGO) / 2;
        f.add(BuiltInDesigns.rect("Logo plate", plateX, plateY, LOGO, LOGO, "#FFFFFF", 5 * PT));
        f.add(BuiltInDesigns.image(Type.LOGO, "Logo", plateX + 2.5 * PT, plateY + 2.5 * PT, LOGO - 5 * PT, LOGO - 5 * PT));
        double textX = logoRight ? 8 * PT : plateX + LOGO + 6 * PT;
        double textW = (logoRight ? plateX - 6 * PT : W - 8 * PT) - textX;
        f.add(BuiltInDesigns.field("School name", Field.SCHOOL_NAME, textX, 2.6, textW, 6.6, 9.5, "#FFFFFF", true, "LEFT"));
        f.add(BuiltInDesigns.field("School address", Field.SCHOOL_ADDRESS, textX, 9.4, textW, 3.6, 5.3, HEADER_SOFT, false, "LEFT"));
        f.add(BuiltInDesigns.field("School phone", Field.SCHOOL_PHONE, textX, 12.8, textW, 2.8, 5.3, HEADER_SOFT, false, "LEFT"));

        // The session, reading upwards on the strip.
        if (design.showSession()) {
            double sw = 22;
            double sh = 3.2;
            double cy = HEADER + 70 * PT;
            f.add(turned(BuiltInDesigns.field("Session", Field.SESSION, STRIP / 2 + 0.9 - sw / 2, cy - sh / 2, sw, sh, 7,
                    "#FFFFFF", true, "CENTER"), 270));
        }

        // The middle: IDENTITY CARD, the photo, the name, then the details.
        double left = CONTENT_LEFT;
        double width = W - RIGHT - left;
        if (!staff) {
            f.add(BuiltInDesigns.text("Card title", "IDENTITY CARD", left, HEADER + 1.6, width, 3.4, 7.5, brand, true, "CENTER"));
        }
        List<IdCardTemplate.Field> details = staff ? design.staffFields() : design.fields();
        double rowStep = (staff ? 8.5 : 9.5) * PT;
        double bottom = H - (staff ? STAFF_STRIP : 0);
        double signTop = bottom - (staff ? 30 : 34) * PT;
        double photoTop = HEADER + (staff ? 7 : 17) * PT;
        double room = signTop - photoTop - 3.5 - 3.4 - 2.1 - details.size() * rowStep - (staff ? 3.2 : 0);
        double photoH = Math.max((staff ? 48 : 56) * PT, Math.min(92 * PT, room));
        double photoW = photoH * 0.8;
        f.add(new Layer("Photo", Type.PHOTO, "Photo", left + (width - photoW) / 2, photoTop, photoW, photoH, null, null,
                "#FFFFFF", brand, 1.3 * PT, 7 * PT, 0, null, false, null, "RECT", false, false));
        double y = photoTop + photoH + 1.4;
        f.add(BuiltInDesigns.field("Name", Field.NAME, left, y, width, 4.4, 9.5, brand, true, "CENTER"));
        y += 4.6;
        if (staff) {
            f.add(BuiltInDesigns.field("Designation", Field.DESIGNATION, left, y, width, 3.2, 7.5, INK, true, "CENTER"));
            y += 3.2;
        }
        y += 0.6;
        double labelX = 32 * PT;
        double colonX = 82 * PT;
        double valueX = colonX + 5 * PT;
        for (int i = 0; i < details.size(); i++) {
            IdCardTemplate.Field d = details.get(i);
            Field field = Field.valueOf(d.name());
            double top = y + i * rowStep;
            f.add(new Layer("Row " + (i + 1) + " label", Type.TEXT, d.label + " label", labelX, top, colonX - labelX - 0.4,
                    rowStep, d.label, field, null, null, 0, 0, 5.8, brand, true, "LEFT", null, false, false));
            f.add(new Layer("Row " + (i + 1) + " colon", Type.TEXT, d.label + " colon", colonX, top, 1.6, rowStep, ":",
                    field, null, null, 0, 0, 6, brand, true, "LEFT", null, false, false));
            f.add(new Layer("Row " + (i + 1), Type.FIELD, d.label, valueX, top, W - RIGHT - valueX, rowStep, null, field,
                    null, null, 0, 0, 6.8, INK, false, "LEFT", null, false, false));
        }

        // The principal.
        double signW = 54 * PT;
        double signX = W - RIGHT - signW;
        f.add(BuiltInDesigns.image(Type.SIGNATURE, "Signature", signX, signTop + 1, signW, bottom - 13 * PT - signTop - 1));
        f.add(BuiltInDesigns.text("Principal", "Principal", signX, bottom - 4.4, signW, 2.8, 6.5, brand, true, "CENTER"));

        if (staff) {
            f.add(BuiltInDesigns.rect("Staff strip", 0, bottom, W, STAFF_STRIP, accent2, 0));
            double qr = 40 * PT;
            f.add(new Layer("QR code", Type.QR, "QR code", 5 * PT, H - 3 * PT - qr, qr, qr, null, null, null, null, 0, 0, 0,
                    null, false, null, null, false, false));
            double from = 5 * PT + qr;
            f.add(BuiltInDesigns.text("Staff", "STAFF", from, bottom + 1.2, W - from, 4.8, 14, brand, true, "CENTER"));
        }
        return new CardLayout(W, H, 3, body, f, null);
    }

    /** One curve: a large circle whose left edge is {@code edge} at {@code centreY}, standing out to the right. */
    private static Layer curve(String name, double edge, double centreY, double r, String fill) {
        return locked(new Layer(name, Type.CIRCLE, name, edge, centreY - r, 2 * r, 2 * r, null, null, fill, null, 0, 0, 0,
                null, false, null, null, false, false));
    }

    /** The background shapes come locked, so a click on the card picks what is on it, not the shape behind. */
    private static Layer locked(Layer l) {
        return new Layer(l.id(), l.type(), l.name(), l.x(), l.y(), l.w(), l.h(), l.text(), l.field(), l.fill(), l.stroke(),
                l.strokeWidth(), l.radius(), l.size(), l.color(), l.bold(), l.align(), l.shape(), l.hidden(), true,
                l.rotation(), l.italic(), l.underline(), l.font(), l.icon());
    }

    private static Layer turned(Layer l, double degrees) {
        return new Layer(l.id(), l.type(), l.name(), l.x(), l.y(), l.w(), l.h(), l.text(), l.field(), l.fill(), l.stroke(),
                l.strokeWidth(), l.radius(), l.size(), l.color(), l.bold(), l.align(), l.shape(), l.hidden(), l.locked(),
                degrees, false, false, null, null);
    }

    private static String hex(Color c) {
        return String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
    }
}
