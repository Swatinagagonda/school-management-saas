package com.schoolmanagement.people.idcard;

/**
 * A saved card style (V75) as a card to print (owner, 2026-12-03). Its options choose a ready drawing: upright or
 * sideways, or the school's own picture behind it; the main and second colours; the logo's side; the details in order;
 * the photo's shape; colours, font, own lines, corners and border (steps 4-6); the back's parts and lines (step 7).
 * A student card never has a QR code or barcode: only a staff back carries a QR code.
 */
final class IdCardStyleRenderer {

    private IdCardStyleRenderer() {
    }

    static CardLayout layout(BuiltInDesigns.Kind kind, IdCardStyleOptions options) {
        boolean ownLine = "OWN_LINE".equals(options.schoolName());
        BuiltInDesigns.Style style = new BuiltInDesigns.Style(options.mainColour(), options.secondColour(),
                "LEFT".equals(options.logoPosition()), options.details(), options.back(),
                "ROUND".equals(options.photoShape()), false, ownLine && !"SIDEWAYS".equals(options.orientation()));
        CardLayout layout;
        if ("PICTURE".equals(options.background())) {
            layout = BuiltInDesigns.ownPicture(kind, style);
            if (options.pictureHeader()) {
                layout = withPictureHeader(layout, kind, options);
            }
        } else if ("SIDEWAYS".equals(options.orientation())) {
            layout = BuiltInDesigns.sideways(kind, style);
        } else {
            layout = BuiltInDesigns.upright(kind, style);
        }
        if (options.back()) {
            java.util.List<CardLayout.Layer> back = backSide(kind, options, layout.widthMm(), layout.heightMm());
            if ("PICTURE".equals(options.backBackground())) {
                back = onBackPicture(back, layout.widthMm(), layout.heightMm());
            }
            layout = new CardLayout(layout.widthMm(), layout.heightMm(), layout.cornerMm(), layout.background(),
                    layout.front(), back, layout.font());
        }
        CardLayout placed = photoAndLogo(BuiltInDesigns.shaped(layout, style), options);
        CardLayout lined = withLines(placed, options.customLines(), "PICTURE".equals(options.background()),
                options.signature());
        return framed(styled(lined, options), options);
    }

    /** The back's parts when none were chosen (styles saved before step 7): all of them, as the ready looks print. */
    private static final java.util.List<String> ALL_BACK_PARTS = IdCardStylePolicy.BACK_PARTS;

    /**
     * The Back side tab (step 7, 2026-12-05): the school's chosen parts in their order -- where to return a found card
     * (the school's name and address), the phone number, the rules -- then up to two lines of its own words. The
     * signature line, when chosen, always sits at the bottom. A staff card's back always carries its QR code for
     * check-in; a student card's back never has a QR code or barcode, whatever is chosen.
     */
    static java.util.List<CardLayout.Layer> backSide(BuiltInDesigns.Kind kind, IdCardStyleOptions o, double w, double h) {
        boolean staff = kind == BuiltInDesigns.Kind.STAFF;
        boolean sideways = w > h;
        java.util.List<String> parts = o.backDetails().isEmpty() ? ALL_BACK_PARTS : o.backDetails();
        boolean sign = parts.contains("SIGNATURE_LINE");
        String main = o.mainColour();
        java.util.List<CardLayout.Layer> back = new java.util.ArrayList<>();
        double band = sideways ? 8 : 9;
        back.add(BuiltInDesigns.rect("Band", 0, 0, w, band, main, 0));
        if (parts.contains("RETURN_ADDRESS")) {
            back.add(BuiltInDesigns.text("Heading", "IF FOUND, PLEASE RETURN TO", 3, (band - 5) / 2, w - 6, 5, 6.5,
                    "#FFFFFF", true, "CENTER"));
        } else {
            back.add(BuiltInDesigns.field("Heading", CardLayout.Field.SCHOOL_NAME, 3, (band - 5) / 2, w - 6, 5, 6.5,
                    "#FFFFFF", true, "CENTER"));
        }
        double foot = h - 2.5;
        double x;
        double width;
        double top;
        double limit;
        String align;
        if (sideways) {
            double column = w - 27;
            if (staff) {
                back.add(BuiltInDesigns.image(CardLayout.Type.QR, "QR code", column + 2.5, 10.5, 18, 18));
                back.add(BuiltInDesigns.image(CardLayout.Type.LOGO, "Logo", column + 7.5, 29.5, 8, 8));
            } else {
                back.add(BuiltInDesigns.image(CardLayout.Type.LOGO, "Logo", column + 4.5, 11, 14, 14));
            }
            if (sign) {
                signature(back, column, foot - 1 - 11.5, 23);
            }
            x = 4;
            width = column - 7;
            top = 11;
            limit = foot - 1;
            align = "LEFT";
        } else {
            back.add(BuiltInDesigns.image(CardLayout.Type.LOGO, "Logo", (w - 12) / 2, 11.5, 12, 12));
            double row = foot - 1 - 11.5;
            if (staff) {
                back.add(BuiltInDesigns.image(CardLayout.Type.QR, "QR code", 4, foot - 1 - 16, 16, 16));
                if (sign) {
                    signature(back, w - 26, row, 22);
                }
                limit = foot - 1 - 16 - 1;
            } else {
                if (sign) {
                    signature(back, (w - 22) / 2, row, 22);
                }
                limit = sign ? row - 1 : foot - 1;
            }
            x = 3;
            width = w - 6;
            top = 25;
            align = "CENTER";
        }
        // The flowing parts, in the school's order; smaller all together if they would not fit.
        java.util.List<CardLayout.Layer> flow = new java.util.ArrayList<>();
        for (String part : parts) {
            switch (part) {
                case "RETURN_ADDRESS" -> {
                    flow.add(BuiltInDesigns.field("School name", CardLayout.Field.SCHOOL_NAME, x, 0, width,
                            sideways ? 7 : 8, sideways ? 7.5 : 8, INK, true, align));
                    flow.add(BuiltInDesigns.field("Address", CardLayout.Field.SCHOOL_ADDRESS, x, 0, width,
                            sideways ? 7 : 8, 6, MUTED, false, align));
                }
                case "PHONE" -> flow.add(BuiltInDesigns.field("Phone", CardLayout.Field.SCHOOL_PHONE, x, 0, width, 4.5,
                        7, main, true, align));
                case "RULES" -> flow.add(BuiltInDesigns.text("Rules",
                        "Carry this card in school every day. It cannot be lent to anyone else.", x, 0, width,
                        sideways ? 7 : 6, 5.5, MUTED, false, align));
                default -> { }
            }
        }
        for (int i = 0; i < o.backLines().size(); i++) {
            flow.add(BuiltInDesigns.text("Back line " + (i + 1), o.backLines().get(i), x, 0, width, 3.5, 6, INK, false,
                    align));
        }
        double gap = 1;
        double total = flow.stream().mapToDouble(CardLayout.Layer::h).sum() + gap * Math.max(0, flow.size() - 1);
        double k = total <= limit - top ? 1 : (limit - top) / total;
        double y = top;
        for (CardLayout.Layer l : flow) {
            back.add(new CardLayout.Layer(l.id(), l.type(), l.name(), l.x(), y, l.w(), l.h() * k, l.text(), l.field(),
                    l.fill(), l.stroke(), l.strokeWidth(), l.radius(), l.size() * k, l.color(), l.bold(), l.align(),
                    l.shape(), l.hidden(), l.locked()));
            y += (l.h() + gap) * k;
        }
        back.add(BuiltInDesigns.rect("Foot", 0, foot, w, 2.5, main, 0));
        return back;
    }

    /**
     * The back on the school's own back picture (owner, 2026-12-06): the picture fills the back; our band and foot
     * are left off so its design shows; the heading, logo, chosen parts, own lines and signature sit on one white box,
     * and a staff card's QR code on a white square of its own, so they read on any picture. Without a picture
     * uploaded the back prints plain behind the same boxes.
     */
    static java.util.List<CardLayout.Layer> onBackPicture(java.util.List<CardLayout.Layer> back, double w, double h) {
        java.util.List<CardLayout.Layer> kept = back.stream()
                .filter(l -> !"Band".equals(l.name()) && !"Foot".equals(l.name()))
                .map(l -> "Heading".equals(l.name()) ? recolour(l, INK) : l)
                .toList();
        java.util.List<CardLayout.Layer> words = kept.stream().filter(l -> l.type() != CardLayout.Type.QR).toList();
        java.util.List<CardLayout.Layer> out = new java.util.ArrayList<>();
        out.add(BuiltInDesigns.image(CardLayout.Type.BACK_PICTURE, "Back picture", 0, 0, w, h));
        if (!words.isEmpty()) {
            double pad = 1.5;
            double x0 = Math.max(1.5, words.stream().mapToDouble(CardLayout.Layer::x).min().orElse(0) - pad);
            double y0 = Math.max(1.5, words.stream().mapToDouble(CardLayout.Layer::y).min().orElse(0) - pad);
            double x1 = Math.min(w - 1.5, words.stream().mapToDouble(l -> l.x() + l.w()).max().orElse(w) + pad);
            double y1 = Math.min(h - 1.5, words.stream().mapToDouble(l -> l.y() + l.h()).max().orElse(h) + pad);
            out.add(BuiltInDesigns.rect("Back box", x0, y0, x1 - x0, y1 - y0, "#FFFFFF", 2));
        }
        for (CardLayout.Layer l : kept) {
            if (l.type() == CardLayout.Type.QR) {
                out.add(BuiltInDesigns.rect("QR box", l.x() - 1, l.y() - 1, l.w() + 2, l.h() + 2, "#FFFFFF", 1));
            }
        }
        // The words over the box; the QR code over its own square.
        out.addAll(kept);
        return out;
    }

    /** The principal's signature, the line under it and the word "Principal". */
    private static void signature(java.util.List<CardLayout.Layer> back, double x, double y, double width) {
        back.add(BuiltInDesigns.image(CardLayout.Type.SIGNATURE, "Signature", x, y, width, 7));
        back.add(BuiltInDesigns.rect("Signature line", x, y + 7.4, width, 0.25, INK, 0));
        back.add(BuiltInDesigns.text("Principal", "Principal", x, y + 7.8, width, 3.5, 5.5, MUTED, false, "CENTER"));
    }

    /**
     * The school's name and logo on its own picture (owner, 2026-12-06): written straight onto the top of the picture,
     * in white, with no band of our own, so the school's own design shows as it is: the logo on the chosen side, the
     * school's name, the card's title and the session, all within the top 18 mm, above the photo. Best on a picture
     * whose top is dark, as most card designs are.
     */
    static CardLayout withPictureHeader(CardLayout layout, BuiltInDesigns.Kind kind, IdCardStyleOptions options) {
        boolean staff = kind == BuiltInDesigns.Kind.STAFF;
        boolean logoLeft = "LEFT".equals(options.logoPosition());
        double w = layout.widthMm();
        double logoX = logoLeft ? 3 : w - 14;
        double nameX = logoLeft ? 15.5 : 3;
        // White unless the school chose another colour for a light picture (owner, 2026-12-11).
        String ink = options.headerColour();
        java.util.List<CardLayout.Layer> header = "OWN_LINE".equals(options.schoolName())
                ? BuiltInDesigns.nameOnItsOwnLine(w, staff, ink, ink)
                : java.util.List.of(
                BuiltInDesigns.image(CardLayout.Type.LOGO, "Logo", logoX, 2.5, 11, 11),
                BuiltInDesigns.field("School name", CardLayout.Field.SCHOOL_NAME, nameX, 2.5, w - 18.5, 7.5, 8.5,
                        ink, true, "LEFT"),
                BuiltInDesigns.text("Card title", staff ? "STAFF IDENTITY CARD" : "STUDENT IDENTITY CARD", nameX, 10,
                        w - 18.5, 4, 5.5, ink, true, "LEFT"),
                BuiltInDesigns.field("Session", CardLayout.Field.SESSION, nameX, 14, w - 18.5, 4, 5.5, ink,
                        false, "LEFT"));
        java.util.List<CardLayout.Layer> front = new java.util.ArrayList<>();
        for (CardLayout.Layer l : layout.front()) {
            front.add(l);
            if (l.type() == CardLayout.Type.PICTURE) {
                front.addAll(header);
            }
        }
        return new CardLayout(w, layout.heightMm(), layout.cornerMm(), layout.background(), front, layout.back(),
                layout.font());
    }

    /** One line of the school's own words: tall enough for 6-point writing. */
    private static final double LINE_MM = 2.8;

    /**
     * The Details tab's own lines (step 5, 2026-12-03): up to three, centred above the card's foot. To make room, the
     * photo, the name and the details below the band move closer together and shrink a little, all by the same amount,
     * so nothing overlaps whatever the card's shape. On the school's own picture the lines sit on a white box.
     */
    static CardLayout withLines(CardLayout layout, java.util.List<String> lines, boolean onPicture) {
        return withLines(layout, lines, onPicture, false);
    }

    /** Photo sizes, against the ready drawing's own: small enough to make room, large without touching the name. */
    private static final java.util.Map<String, Double> PHOTO_SIZES = java.util.Map.of("SMALL", 0.85, "MEDIUM", 1.0,
            "LARGE", 1.1);
    private static final java.util.Map<String, Double> LOGO_SIZES = java.util.Map.of("SMALL", 0.8, "MEDIUM", 1.0,
            "LARGE", 1.2);
    /** How far a sideways card's writing moves left when the photo goes to the right. */
    private static final double SIDEWAYS_SHIFT = 27;

    /**
     * The Photo and logo tab (step 6, 2026-12-05): the photo's size (kept centred on its place), its position, a bold
     * border, and the logo's size on both sides. On an upright card the photo can go left, centre or right; on a
     * sideways card left or right, the name and details moving to the other side.
     */
    static CardLayout photoAndLogo(CardLayout layout, IdCardStyleOptions options) {
        double size = PHOTO_SIZES.getOrDefault(options.photoSize(), 1.0);
        double logo = LOGO_SIZES.getOrDefault(options.logoSize(), 1.0);
        boolean sideways = layout.widthMm() > layout.heightMm();
        CardLayout.Layer photo = layout.front().stream().filter(l -> l.type() == CardLayout.Type.PHOTO).findFirst()
                .orElse(null);
        // Where the card's body starts: under the band's edge (2026-12-06: a round photo sits lower than the name, so
        // the photo's own top would leave the name behind, under the photo).
        double bodyTop = layout.front().stream().filter(l -> "Band edge".equals(l.name()))
                .mapToDouble(l -> l.y() + l.h()).max().orElse(photo == null ? 0 : photo.y());
        java.util.List<CardLayout.Layer> front = new java.util.ArrayList<>();
        for (CardLayout.Layer l : layout.front()) {
            if (l.type() == CardLayout.Type.PHOTO) {
                double w = l.w() * size;
                double h = l.h() * size;
                double x = l.x() + (l.w() - w) / 2;
                double margin = 4;
                switch (options.photoPosition()) {
                    case "LEFT" -> x = sideways ? x : margin;
                    case "RIGHT" -> x = sideways ? layout.widthMm() - (l.x() + l.w() / 2) - w / 2
                            : layout.widthMm() - margin - w;
                    default -> { }
                }
                front.add(new CardLayout.Layer(l.id(), l.type(), l.name(), x, l.y() + (l.h() - h) / 2, w, h, l.text(),
                        l.field(), l.fill(), l.stroke(), options.photoBorder() ? 0.9 : l.strokeWidth(), l.radius(),
                        l.size(), l.color(), l.bold(), l.align(), l.shape(), l.hidden(), l.locked()));
            } else if (sideways && "RIGHT".equals(options.photoPosition()) && photo != null && l.y() >= bodyTop - 0.01
                    && l.x() > photo.x() + photo.w() && !"Foot".equals(l.name())) {
                front.add(moved(l, -SIDEWAYS_SHIFT));
            } else if (l.type() == CardLayout.Type.LOGO) {
                front.add(scaled(l, logo));
            } else {
                front.add(l);
            }
        }
        java.util.List<CardLayout.Layer> back = layout.back() == null ? null : layout.back().stream()
                .map(l -> l.type() == CardLayout.Type.LOGO ? scaled(l, logo) : l).toList();
        return new CardLayout(layout.widthMm(), layout.heightMm(), layout.cornerMm(), layout.background(), front, back,
                layout.font());
    }

    private static CardLayout.Layer moved(CardLayout.Layer l, double dx) {
        return new CardLayout.Layer(l.id(), l.type(), l.name(), l.x() + dx, l.y(), l.w(), l.h(), l.text(), l.field(),
                l.fill(), l.stroke(), l.strokeWidth(), l.radius(), l.size(), l.color(), l.bold(), l.align(), l.shape(),
                l.hidden(), l.locked());
    }

    /** A logo made larger or smaller about its own centre. */
    private static CardLayout.Layer scaled(CardLayout.Layer l, double k) {
        double w = l.w() * k;
        double h = l.h() * k;
        return new CardLayout.Layer(l.id(), l.type(), l.name(), l.x() + (l.w() - w) / 2, l.y() + (l.h() - h) / 2, w, h,
                l.text(), l.field(), l.fill(), l.stroke(), l.strokeWidth(), l.radius(), l.size(), l.color(), l.bold(),
                l.align(), l.shape(), l.hidden(), l.locked());
    }

    /** The signature on the front: its picture and the word "Principal" under it. */
    private static final double SIGN_W = 20;
    private static final double SIGN_H = 7.5;

    /**
     * The own lines and, when chosen, the principal's signature on the front (step 6): the signature at the right of
     * the room made above the foot, the lines beside it.
     */
    static CardLayout withLines(CardLayout layout, java.util.List<String> lines, boolean onPicture, boolean signature) {
        if (lines == null) {
            lines = java.util.List.of();
        }
        if (lines.isEmpty() && !signature) {
            return layout;
        }
        CardLayout.Layer photo = layout.front().stream().filter(l -> l.type() == CardLayout.Type.PHOTO).findFirst()
                .orElse(null);
        if (photo == null) {
            return layout;
        }
        double top = photo.y();
        double bottom = layout.front().stream().filter(l -> "Foot".equals(l.name())).mapToDouble(CardLayout.Layer::y)
                .findFirst().orElse(layout.heightMm() - 3);
        double need = Math.max(lines.size() * LINE_MM, signature ? SIGN_H : 0) + 0.8;
        double k = (bottom - top - need) / (bottom - top);
        java.util.List<CardLayout.Layer> front = new java.util.ArrayList<>();
        for (CardLayout.Layer l : layout.front()) {
            boolean below = l.y() >= top - 0.01 && !"Foot".equals(l.name()) && l.type() != CardLayout.Type.PICTURE;
            front.add(below ? squeezed(l, top, k) : l);
        }
        double y = bottom - need + 0.4;
        double w = layout.widthMm();
        if (onPicture) {
            front.add(BuiltInDesigns.rect("Lines box", 3, y - 0.4, w - 6, need, "#FFFFFF", 1.5));
        }
        double linesW = signature ? w - 8 - SIGN_W - 1 : w - 8;
        double linesY = y + (need - 0.8 - lines.size() * LINE_MM) / 2;
        for (int i = 0; i < lines.size(); i++) {
            front.add(BuiltInDesigns.text("Own line " + (i + 1), lines.get(i), 4, linesY + i * LINE_MM, linesW, LINE_MM,
                    6, INK, false, "CENTER"));
        }
        if (signature) {
            double x = w - 4 - SIGN_W;
            front.add(BuiltInDesigns.image(CardLayout.Type.SIGNATURE, "Front signature", x, y, SIGN_W, 5));
            front.add(BuiltInDesigns.text("Front signature caption", "Principal", x, y + 5, SIGN_W, 2.5, 5, MUTED, false,
                    "CENTER"));
        }
        return new CardLayout(w, layout.heightMm(), layout.cornerMm(), layout.background(), front, layout.back(),
                layout.font());
    }

    /** A layer moved up towards {@code top} and made smaller by {@code k}; a photo keeps its shape and its centre. */
    private static CardLayout.Layer squeezed(CardLayout.Layer l, double top, double k) {
        boolean photo = l.type() == CardLayout.Type.PHOTO;
        double w = photo ? l.w() * k : l.w();
        double x = photo ? l.x() + (l.w() - w) / 2 : l.x();
        return new CardLayout.Layer(l.id(), l.type(), l.name(), x, top + (l.y() - top) * k, w, l.h() * k, l.text(),
                l.field(), l.fill(), l.stroke(), l.strokeWidth(), l.radius(), l.size() * k, l.color(), l.bold(),
                l.align(), l.shape(), l.hidden(), l.locked());
    }

    /**
     * The card's corners and border (step 5): square or rounded corners, and no border, a thin or a thick one in the
     * main colour, drawn just inside the edge on both sides of the card.
     */
    static CardLayout framed(CardLayout layout, IdCardStyleOptions options) {
        double corner = "SQUARE".equals(options.corners()) ? 0 : 3;
        double width = switch (options.border()) {
            case "THIN" -> 0.4;
            case "THICK" -> 1.0;
            default -> 0;
        };
        java.util.List<CardLayout.Layer> front = bordered(layout.front(), layout, width, corner, options.mainColour());
        java.util.List<CardLayout.Layer> back = layout.back() == null ? null
                : bordered(layout.back(), layout, width, corner, options.mainColour());
        return new CardLayout(layout.widthMm(), layout.heightMm(), corner, layout.background(), front, back,
                layout.font());
    }

    private static java.util.List<CardLayout.Layer> bordered(java.util.List<CardLayout.Layer> layers, CardLayout layout,
                                                           double width, double corner, String colour) {
        if (width <= 0) {
            return layers;
        }
        java.util.List<CardLayout.Layer> all = new java.util.ArrayList<>(layers);
        all.add(new CardLayout.Layer("Border", CardLayout.Type.RECT, "Border", width / 2, width / 2,
                layout.widthMm() - width, layout.heightMm() - width, null, null, null, colour, width,
                Math.max(0, corner - width / 2), 0, null, false, null, null, false, false));
        return all;
    }

    /** The drawing's dark writing, as the ready-made looks write it. */
    private static final String INK = "#111827";
    private static final String MUTED = "#4B5563";
    private static final String SOFT = "#EEF2F7";
    private static final java.util.Set<String> BOXES = java.util.Set.of("Name box", "Details box", "Lines box", "Back box");
    /** How many bands make a gradient: smooth enough at card size. */
    private static final int BANDS = 32;

    /**
     * The Colours tab (step 4, 2026-12-03): the name and details in the text colour; the card behind them in the
     * background colour, or a gradient from it to the second colour; the font. The band and the school's own picture
     * keep theirs.
     */
    static CardLayout styled(CardLayout layout, IdCardStyleOptions options) {
        java.util.List<CardLayout.Layer> front = painted(layout.front(), layout, options);
        // The back has the same background (step 7, 2026-12-05): its writing takes the same colours.
        java.util.List<CardLayout.Layer> back = layout.back() == null ? null : painted(layout.back(), layout, options);
        return new CardLayout(layout.widthMm(), layout.heightMm(), layout.cornerMm(), options.backgroundColour(), front,
                back, options.font());
    }

    private static java.util.List<CardLayout.Layer> painted(java.util.List<CardLayout.Layer> layers, CardLayout layout,
                                                          IdCardStyleOptions options) {
        java.util.List<CardLayout.Layer> front = new java.util.ArrayList<>();
        if ("GRADIENT".equals(options.background())) {
            java.awt.Color from = java.awt.Color.decode(options.backgroundColour());
            java.awt.Color to = java.awt.Color.decode(options.secondColour());
            double step = layout.heightMm() / BANDS;
            for (int i = 0; i < BANDS; i++) {
                double t = i / (double) (BANDS - 1);
                String hex = String.format("#%02X%02X%02X",
                        mix(from.getRed(), to.getRed(), t), mix(from.getGreen(), to.getGreen(), t),
                        mix(from.getBlue(), to.getBlue(), t));
                front.add(BuiltInDesigns.rect("Gradient " + (i + 1), 0, i * step, layout.widthMm(), step + 0.05, hex, 0));
            }
        }
        // Light writing (on a dark card) would vanish on the pale name and details boxes: those boxes then take the
        // card's background colour, and the grey labels the text colour.
        boolean light = IdCardStylePolicy.contrast(options.textColour(), SOFT) < IdCardStylePolicy.MIN_CONTRAST;
        for (CardLayout.Layer layer : layers) {
            if (INK.equalsIgnoreCase(layer.color()) || light && MUTED.equalsIgnoreCase(layer.color())) {
                front.add(recolour(layer, options.textColour()));
            } else if ("Signature line".equals(layer.name())) {
                front.add(refill(layer, options.textColour()));
            } else if (light && BOXES.contains(layer.name())) {
                front.add(refill(layer, options.backgroundColour()));
            } else {
                front.add(layer);
            }
        }
        return front;
    }

    private static CardLayout.Layer refill(CardLayout.Layer l, String fill) {
        return new CardLayout.Layer(l.id(), l.type(), l.name(), l.x(), l.y(), l.w(), l.h(), l.text(), l.field(), fill,
                l.stroke(), l.strokeWidth(), l.radius(), l.size(), l.color(), l.bold(), l.align(), l.shape(), l.hidden(),
                l.locked());
    }

    private static int mix(int a, int b, double t) {
        return (int) Math.round(a + (b - a) * t);
    }

    private static CardLayout.Layer recolour(CardLayout.Layer l, String colour) {
        return new CardLayout.Layer(l.id(), l.type(), l.name(), l.x(), l.y(), l.w(), l.h(), l.text(), l.field(), l.fill(),
                l.stroke(), l.strokeWidth(), l.radius(), l.size(), colour, l.bold(), l.align(), l.shape(), l.hidden(),
                l.locked());
    }
}
