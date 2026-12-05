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
        return styled(BuiltInDesigns.shaped(layout, style), options);
    }

    /** The drawing's dark writing, as the ready-made looks write it. */
    private static final String INK = "#111827";
    private static final String MUTED = "#4B5563";
    private static final String SOFT = "#EEF2F7";
    private static final java.util.Set<String> BOXES = java.util.Set.of("Name box", "Details box");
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
