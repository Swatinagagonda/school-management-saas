package com.schoolmanagement.people.idcard;

/**
 * A saved card style (V75) as a card to print (owner, 2026-12-03). Its options choose a ready drawing: upright or
 * sideways, or the school's own picture behind it; the main and second colours; the logo's side; the details in order;
 * the photo's shape; the back. Options the editor adds later (fonts, own lines, sizes, borders) print from the steps
 * that add them. A student card never has a QR code or barcode: the drawings put a QR code on staff backs only.
 */
final class IdCardStyleRenderer {

    private IdCardStyleRenderer() {
    }

    static CardLayout layout(BuiltInDesigns.Kind kind, IdCardStyleOptions options) {
        BuiltInDesigns.Style style = new BuiltInDesigns.Style(options.mainColour(), options.secondColour(),
                "LEFT".equals(options.logoPosition()), options.details(), options.back(),
                "ROUND".equals(options.photoShape()), false);
        CardLayout layout;
        if ("PICTURE".equals(options.background())) {
            layout = BuiltInDesigns.ownPicture(kind, style);
        } else if ("SIDEWAYS".equals(options.orientation())) {
            layout = BuiltInDesigns.sideways(kind, style);
        } else {
            layout = BuiltInDesigns.upright(kind, style);
        }
        CardLayout placed = photoAndLogo(BuiltInDesigns.shaped(layout, style), options);
        CardLayout lined = withLines(placed, options.customLines(), "PICTURE".equals(options.background()),
                options.signature());
        return framed(styled(lined, options), options);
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
            } else if (sideways && "RIGHT".equals(options.photoPosition()) && photo != null && l.y() >= photo.y() - 0.01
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
    private static final java.util.Set<String> BOXES = java.util.Set.of("Name box", "Details box", "Lines box");
    /** How many bands make a gradient: smooth enough at card size. */
    private static final int BANDS = 32;

    /**
     * The Colours tab (step 4, 2026-12-03): the name and details in the text colour; the card behind them in the
     * background colour, or a gradient from it to the second colour; the font. The band and the school's own picture
     * keep theirs.
     */
    static CardLayout styled(CardLayout layout, IdCardStyleOptions options) {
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
        for (CardLayout.Layer layer : layout.front()) {
            if (INK.equalsIgnoreCase(layer.color()) || light && MUTED.equalsIgnoreCase(layer.color())) {
                front.add(recolour(layer, options.textColour()));
            } else if (light && BOXES.contains(layer.name())) {
                front.add(refill(layer, options.backgroundColour()));
            } else {
                front.add(layer);
            }
        }
        return new CardLayout(layout.widthMm(), layout.heightMm(), layout.cornerMm(), options.backgroundColour(), front,
                layout.back(), options.font());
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
