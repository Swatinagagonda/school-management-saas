package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;

import java.awt.Color;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What a saved card style may choose (owner, 2026-12-03): each option from its fixed list, text that reads on its
 * background, at most three lines of the school's own words (two on the back), details a card of that kind may show.
 * Nothing is a free position. A student card never has a QR code or barcode, whatever is chosen: no option offers one.
 */
final class IdCardStylePolicy {

    static final int MAX_STYLES = 20;
    static final int MAX_LINES = 3;
    static final int MAX_BACK_LINES = 2;
    static final int MAX_LINE_LENGTH = 60;
    /** An upright card with more details than this has room for one own line only (2026-12-06). */
    static final int FULL_AT = 4;
    /** WCAG AA for small text. */
    static final double MIN_CONTRAST = 4.5;

    static final Set<String> ORIENTATIONS = Set.of("UPRIGHT", "SIDEWAYS");
    static final Set<String> BACKGROUNDS = Set.of("PLAIN", "GRADIENT", "PICTURE");
    /** The fonts a card can print, bundled with the app; both write Hindi and Kannada names too (2026-12-03). */
    static final Set<String> FONTS = Set.of("NOTO_SANS", "NOTO_SERIF");
    static final Set<String> PHOTO_SHAPES = Set.of("ROUND", "SQUARE", "ROUNDED");
    static final Set<String> SIZES = Set.of("SMALL", "MEDIUM", "LARGE");
    static final Set<String> POSITIONS = Set.of("LEFT", "CENTRE", "RIGHT");
    static final Set<String> CORNERS = Set.of("SQUARE", "ROUNDED");
    static final Set<String> BORDERS = Set.of("NONE", "THIN", "THICK");
    /** The back: plain, or the school's own back picture (2026-12-06). */
    static final Set<String> BACK_BACKGROUNDS = Set.of("PLAIN", "PICTURE");
    static final List<String> BACK_PARTS = List.of("RETURN_ADDRESS", "PHONE", "SIGNATURE_LINE", "RULES");

    private static final Pattern HEX = Pattern.compile("#[0-9A-F]{6}");

    private IdCardStylePolicy() {
    }

    /** The options, checked and tidied; refused with the reason when something is not allowed. */
    static IdCardStyleOptions check(BuiltInDesigns.Kind kind, IdCardStyleOptions o) {
        one(o.orientation(), ORIENTATIONS, "Choose upright or sideways.");
        String main = colour(o.mainColour(), "main");
        String second = colour(o.secondColour(), "second");
        String text = colour(o.textColour(), "text");
        String background = colour(o.backgroundColour(), "background");
        one(o.background(), BACKGROUNDS, "Choose a plain, gradient or picture background.");
        one(o.font(), FONTS, "Choose one of the fonts offered.");
        if (contrast(text, background) < MIN_CONTRAST) {
            throw new BusinessRuleException("The text colour would be hard to read on this background. Choose a darker or lighter one.");
        }
        // A gradient runs from the background colour to the second colour: the writing must read on both ends.
        if ("GRADIENT".equals(o.background()) && contrast(text, second) < MIN_CONTRAST) {
            throw new BusinessRuleException("The text colour would be hard to read where the gradient reaches the second colour. Choose another text or second colour.");
        }
        if (contrast("#FFFFFF", main) < MIN_CONTRAST) {
            throw new BusinessRuleException("The main colour is too light: the white writing on it would be hard to read.");
        }
        List<String> allowed = kind == BuiltInDesigns.Kind.STAFF ? IdCardDesignPolicy.STAFF_CHOICES
                : IdCardDesignPolicy.STUDENT_CHOICES;
        List<String> details = inOrder(o.details(), allowed, "A card of this kind cannot show that detail.");
        // An upright card with more than four details is full (2026-12-06): one line of the school's own words at most.
        if (!"SIDEWAYS".equals(o.orientation()) || "PICTURE".equals(o.background())) {
            if (details.size() > FULL_AT && lines(o.customLines(), MAX_LINES).size() > 1) {
                throw new BusinessRuleException("This upright card is full: with " + details.size()
                        + " details it has room for one line of your own. Remove a line or a detail, or choose Sideways.");
            }
        }
        if (details.size() > IdCardDesignPolicy.MAX_DETAILS) {
            throw new BusinessRuleException("A card can show up to " + IdCardDesignPolicy.MAX_DETAILS
                    + " details, so each stays readable. Untick one, then try again.");
        }
        List<String> lines = lines(o.customLines(), MAX_LINES);
        one(o.photoShape(), PHOTO_SHAPES, "Choose a round, square or rounded photo.");
        one(o.photoSize(), SIZES, "Choose a small, medium or large photo.");
        one(o.photoPosition(), POSITIONS, "Choose where the photo goes: left, centre or right.");
        one(o.logoPosition(), POSITIONS, "Choose where the logo goes: left, centre or right.");
        one(o.logoSize(), SIZES, "Choose a small, medium or large logo.");
        one(o.corners(), CORNERS, "Choose square or rounded corners.");
        one(o.border(), BORDERS, "Choose no border, a thin one or a thick one.");
        one(o.backBackground(), BACK_BACKGROUNDS, "Choose a plain back or your own back picture.");
        one(o.schoolName(), IdCardDesignPolicy.SCHOOL_NAMES, "Choose where the school name goes: beside the logo or on its own line.");
        if (o.base() != null) {
            try {
                IdCardDesignPolicy.Look.valueOf(o.base());
            } catch (IllegalArgumentException e) {
                throw new BusinessRuleException("Choose a design: Classic, Modern upright, Modern sideways or My own picture.");
            }
        }
        List<String> backDetails = inOrder(o.backDetails(), BACK_PARTS, "The back cannot show that.");
        List<String> backLines = lines(o.backLines(), MAX_BACK_LINES);
        return new IdCardStyleOptions(o.orientation(), main, second, text, background, o.background(), o.font(), details,
                lines, o.photoShape(), o.photoSize(), o.photoPosition(), o.photoBorder(), o.logoPosition(), o.logoSize(),
                o.signature(), o.corners(), o.border(), o.back(), backDetails, backLines, o.pictureHeader(),
                o.backBackground(), o.schoolName(), o.base(), colour(o.headerColour(), "school name"));
    }

    private static void one(String value, Set<String> allowed, String message) {
        if (!allowed.contains(value)) {
            throw new BusinessRuleException(message);
        }
    }

    private static String colour(String value, String which) {
        String hex = value.toUpperCase(Locale.ROOT);
        if (!HEX.matcher(hex).matches()) {
            throw new BusinessRuleException("Choose a " + which + " colour, such as #0D2B54.");
        }
        return hex;
    }

    /** Each one allowed, each once, in the order chosen. */
    private static List<String> inOrder(List<String> chosen, List<String> allowed, String message) {
        List<String> tidy = List.copyOf(new LinkedHashSet<>(chosen));
        for (String item : tidy) {
            if (!allowed.contains(item)) {
                throw new BusinessRuleException(message);
            }
        }
        return tidy;
    }

    /** The school's own words: blank lines dropped, each line short, not too many. */
    private static List<String> lines(List<String> chosen, int max) {
        List<String> kept = chosen.stream().map(String::strip).filter(l -> !l.isEmpty()).toList();
        if (kept.size() > max) {
            throw new BusinessRuleException("Up to " + max + " lines of your own words.");
        }
        for (String line : kept) {
            if (line.length() > MAX_LINE_LENGTH) {
                throw new BusinessRuleException("Keep each line under " + MAX_LINE_LENGTH + " characters.");
            }
        }
        return kept;
    }

    /** WCAG contrast between two colours. */
    static double contrast(String a, String b) {
        double la = luminance(Color.decode(a));
        double lb = luminance(Color.decode(b));
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(Color c) {
        return 0.2126 * channel(c.getRed()) + 0.7152 * channel(c.getGreen()) + 0.0722 * channel(c.getBlue());
    }

    private static double channel(int value) {
        double v = value / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
}
