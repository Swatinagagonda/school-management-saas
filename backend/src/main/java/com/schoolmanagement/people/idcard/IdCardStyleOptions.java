package com.schoolmanagement.people.idcard;

import java.util.List;

/**
 * A saved card style's choices (owner, 2026-12-03, V75): options only, each from a fixed list, never a free position.
 * Left out, an option takes the plain default. {@link IdCardStylePolicy} checks every one before a style is saved.
 *
 * @param orientation      UPRIGHT or SIDEWAYS
 * @param mainColour       "#RRGGBB": the band
 * @param secondColour     "#RRGGBB": the accent line and the gradient's other end
 * @param textColour       "#RRGGBB": the name and details; must read on the background
 * @param backgroundColour "#RRGGBB": the card behind the details
 * @param background       PLAIN, GRADIENT or PICTURE (the school's own card picture)
 * @param font             one of the fonts the cards can print
 * @param details          the details shown, in order; the rest are hidden
 * @param customLines      up to 3 lines of the school's own words
 * @param photoShape       ROUND, SQUARE or ROUNDED
 * @param photoSize        SMALL, MEDIUM or LARGE
 * @param photoPosition    LEFT, CENTRE or RIGHT
 * @param photoBorder      a bold line round the photo in the main colour, instead of the thin one every photo has
 * @param logoPosition     LEFT, CENTRE or RIGHT
 * @param logoSize         SMALL, MEDIUM or LARGE
 * @param signature        print the principal's signature on the front too (the back has its own)
 * @param corners          SQUARE or ROUNDED
 * @param border           NONE, THIN or THICK
 * @param back             print a back side
 * @param backDetails      the back's parts, in order: RETURN_ADDRESS, PHONE, SIGNATURE_LINE, RULES
 * @param backLines        up to 2 lines of the school's own words on the back
 * @param backBackground   PLAIN or PICTURE: the back on the school's own back picture (2026-12-06); plain unless
 *                         chosen, so styles saved before print as they did
 * @param schoolName       on an upright card: BESIDE the logo, or on its OWN_LINE, larger (2026-12-06); beside
 *                         unless chosen, so styles saved before print as they did
 * @param pictureHeader    on the school's own picture, print the school's name and logo in white at the top
 *                         (2026-12-06); off unless chosen, so styles saved before print as they did
 */
public record IdCardStyleOptions(
        String orientation,
        String mainColour,
        String secondColour,
        String textColour,
        String backgroundColour,
        String background,
        String font,
        List<String> details,
        List<String> customLines,
        String photoShape,
        String photoSize,
        String photoPosition,
        Boolean photoBorder,
        String logoPosition,
        String logoSize,
        Boolean signature,
        String corners,
        String border,
        Boolean back,
        List<String> backDetails,
        List<String> backLines,
        Boolean pictureHeader,
        String backBackground,
        String schoolName,
        /**
         * The ready-made design this style was copied from (owner, 2026-12-11, "ok a"): CLASSIC, MODERN_UPRIGHT,
         * MODERN_SIDEWAYS or OWN_PICTURE. The style is then drawn by that design, in its own colour, logo side,
         * details, photo shape, back and school name, so a copy looks like what it was copied from. Null: the style's
         * own layout, as before.
         */
        String base,
        /**
         * The colour of the school's name, title and session printed on the school's own picture (owner, 2026-12-11:
         * white could not be read on a light picture). White when left out.
         */
        String headerColour,
        /**
         * A card drawn in the free designer (owner, 2026-12-11, like sdev's maker): every item placed by hand. When
         * set, this is what prints, and the options above are not used. Null: the style's options draw the card.
         */
        CardLayout layout
) {
    public IdCardStyleOptions {
        orientation = orDefault(orientation, "UPRIGHT");
        mainColour = orDefault(mainColour, "#0D2B54");
        secondColour = orDefault(secondColour, "#F2B705");
        textColour = orDefault(textColour, "#111827");
        backgroundColour = orDefault(backgroundColour, "#FFFFFF");
        background = orDefault(background, "PLAIN");
        font = orDefault(font, "NOTO_SANS");
        details = details == null ? List.of() : List.copyOf(details);
        customLines = customLines == null ? List.of() : List.copyOf(customLines);
        photoShape = orDefault(photoShape, "ROUNDED");
        photoSize = orDefault(photoSize, "MEDIUM");
        photoPosition = orDefault(photoPosition, "CENTRE");
        photoBorder = Boolean.TRUE.equals(photoBorder);
        logoPosition = orDefault(logoPosition, "RIGHT");
        logoSize = orDefault(logoSize, "MEDIUM");
        signature = Boolean.TRUE.equals(signature);
        corners = orDefault(corners, "ROUNDED");
        border = orDefault(border, "NONE");
        back = Boolean.TRUE.equals(back);
        backDetails = backDetails == null ? List.of() : List.copyOf(backDetails);
        backLines = backLines == null ? List.of() : List.copyOf(backLines);
        pictureHeader = Boolean.TRUE.equals(pictureHeader);
        backBackground = orDefault(backBackground, "PLAIN");
        schoolName = orDefault(schoolName, "BESIDE");
        base = base == null || base.isBlank() ? null : base.strip();
        headerColour = orDefault(headerColour, "#FFFFFF");
    }

    /** Options as saved before the free designer (2026-12-11): drawn from the options. */
    public IdCardStyleOptions(String orientation, String mainColour, String secondColour, String textColour,
                              String backgroundColour, String background, String font, List<String> details,
                              List<String> customLines, String photoShape, String photoSize, String photoPosition,
                              Boolean photoBorder, String logoPosition, String logoSize, Boolean signature,
                              String corners, String border, Boolean back, List<String> backDetails,
                              List<String> backLines, Boolean pictureHeader, String backBackground, String schoolName,
                              String base, String headerColour) {
        this(orientation, mainColour, secondColour, textColour, backgroundColour, background, font, details,
                customLines, photoShape, photoSize, photoPosition, photoBorder, logoPosition, logoSize, signature,
                corners, border, back, backDetails, backLines, pictureHeader, backBackground, schoolName, base,
                headerColour, null);
    }

    /** Options as saved before the picture header's own colour (2026-12-11): white. */
    public IdCardStyleOptions(String orientation, String mainColour, String secondColour, String textColour,
                              String backgroundColour, String background, String font, List<String> details,
                              List<String> customLines, String photoShape, String photoSize, String photoPosition,
                              Boolean photoBorder, String logoPosition, String logoSize, Boolean signature,
                              String corners, String border, Boolean back, List<String> backDetails,
                              List<String> backLines, Boolean pictureHeader, String backBackground, String schoolName,
                              String base) {
        this(orientation, mainColour, secondColour, textColour, backgroundColour, background, font, details,
                customLines, photoShape, photoSize, photoPosition, photoBorder, logoPosition, logoSize, signature,
                corners, border, back, backDetails, backLines, pictureHeader, backBackground, schoolName, base, null);
    }

    /** Options as saved before a style could keep its ready-made design (2026-12-11): its own layout. */
    public IdCardStyleOptions(String orientation, String mainColour, String secondColour, String textColour,
                              String backgroundColour, String background, String font, List<String> details,
                              List<String> customLines, String photoShape, String photoSize, String photoPosition,
                              Boolean photoBorder, String logoPosition, String logoSize, Boolean signature,
                              String corners, String border, Boolean back, List<String> backDetails,
                              List<String> backLines, Boolean pictureHeader, String backBackground, String schoolName) {
        this(orientation, mainColour, secondColour, textColour, backgroundColour, background, font, details,
                customLines, photoShape, photoSize, photoPosition, photoBorder, logoPosition, logoSize, signature,
                corners, border, back, backDetails, backLines, pictureHeader, backBackground, schoolName, null, null);
    }

    /** Options as saved before the school name's place (2026-12-06): beside the logo. */
    public IdCardStyleOptions(String orientation, String mainColour, String secondColour, String textColour,
                              String backgroundColour, String background, String font, List<String> details,
                              List<String> customLines, String photoShape, String photoSize, String photoPosition,
                              Boolean photoBorder, String logoPosition, String logoSize, Boolean signature,
                              String corners, String border, Boolean back, List<String> backDetails,
                              List<String> backLines, Boolean pictureHeader, String backBackground) {
        this(orientation, mainColour, secondColour, textColour, backgroundColour, background, font, details,
                customLines, photoShape, photoSize, photoPosition, photoBorder, logoPosition, logoSize, signature,
                corners, border, back, backDetails, backLines, pictureHeader, backBackground, null);
    }

    /** Options as saved before the back picture (2026-12-06): a plain back. */
    public IdCardStyleOptions(String orientation, String mainColour, String secondColour, String textColour,
                              String backgroundColour, String background, String font, List<String> details,
                              List<String> customLines, String photoShape, String photoSize, String photoPosition,
                              Boolean photoBorder, String logoPosition, String logoSize, Boolean signature,
                              String corners, String border, Boolean back, List<String> backDetails,
                              List<String> backLines, Boolean pictureHeader) {
        this(orientation, mainColour, secondColour, textColour, backgroundColour, background, font, details,
                customLines, photoShape, photoSize, photoPosition, photoBorder, logoPosition, logoSize, signature,
                corners, border, back, backDetails, backLines, pictureHeader, null);
    }

    /** Options as saved before the picture's school name and logo (2026-12-06): without them. */
    public IdCardStyleOptions(String orientation, String mainColour, String secondColour, String textColour,
                              String backgroundColour, String background, String font, List<String> details,
                              List<String> customLines, String photoShape, String photoSize, String photoPosition,
                              Boolean photoBorder, String logoPosition, String logoSize, Boolean signature,
                              String corners, String border, Boolean back, List<String> backDetails,
                              List<String> backLines) {
        this(orientation, mainColour, secondColour, textColour, backgroundColour, background, font, details,
                customLines, photoShape, photoSize, photoPosition, photoBorder, logoPosition, logoSize, signature,
                corners, border, back, backDetails, backLines, null);
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.strip();
    }
}
