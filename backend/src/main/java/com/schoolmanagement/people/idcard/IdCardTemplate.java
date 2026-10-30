package com.schoolmanagement.people.idcard;

import java.awt.Color;
import java.util.List;

/**
 * How an ID card looks: its colours, where the logo sits, and which details
 * it prints, in order. {@link IdCardPdf} draws whatever template it is given,
 * so a new design is a new template here, not new drawing code.
 *
 * <p>One design ships for now ({@link #CLASSIC}, the owner's sample of
 * 2026-10-30). The way in for a school's own choices later -- a brand colour,
 * and one of two or three designs -- is {@link #forSchool}: a school setting
 * picks the design and the colour, and nothing else changes. There is
 * deliberately no card designer.
 *
 * @param brand       the header band and the strip down the left
 * @param accent      the first curve along the strip
 * @param accent2     the second curve along the strip
 * @param body        the card's background below the band
 * @param logo        where the school's logo sits
 * @param fields      the details under the child's name, in order. Only
 *                    these may ever appear: never the date of birth,
 *                    admission number or parent's details (owner, 2026-10-30)
 * @param showSession the session written up the strip
 */
record IdCardTemplate(
        String id,
        Color brand,
        Color accent,
        Color accent2,
        Color body,
        LogoPosition logo,
        List<Field> fields,
        boolean showSession
) {

    enum LogoPosition {
        /** In the header band's top right corner, the school's name beside it. */
        HEADER_RIGHT,
        /** In the header band's top left corner, the school's name beside it. */
        HEADER_LEFT
    }

    /** A detail a card may print under the child's name. */
    enum Field {
        CLASS_SECTION("CLASS & SEC"),
        ROLL_NUMBER("ROLL NO"),
        BLOOD_GROUP("BLOOD GROUP"),
        VALID_TILL("VALID TILL");

        final String label;

        Field(String label) {
            this.label = label;
        }
    }

    /** The owner's sample: navy, a green and a yellow curve, the logo top right. */
    static final IdCardTemplate CLASSIC = new IdCardTemplate(
            "classic",
            new Color(13, 43, 84),
            new Color(46, 158, 68),
            new Color(242, 183, 5),
            new Color(241, 246, 252),
            LogoPosition.HEADER_RIGHT,
            List.of(Field.CLASS_SECTION, Field.ROLL_NUMBER, Field.BLOOD_GROUP, Field.VALID_TILL),
            true);

    IdCardTemplate {
        fields = List.copyOf(fields);
    }

    /**
     * The design a school's cards use. Today every school gets
     * {@link #CLASSIC}; a school setting for the design and the brand colour
     * comes in here, e.g. {@code byId(setting.design()).withBrand(setting.colour())}.
     */
    static IdCardTemplate forSchool() {
        return CLASSIC;
    }

    /** The same design in a school's own colour. */
    IdCardTemplate withBrand(Color colour) {
        return new IdCardTemplate(id, colour, accent, accent2, body, logo, fields, showSession);
    }

    IdCardTemplate withLogo(LogoPosition position) {
        return new IdCardTemplate(id, brand, accent, accent2, body, position, fields, showSession);
    }

    IdCardTemplate withFields(List<Field> chosen) {
        return new IdCardTemplate(id, brand, accent, accent2, body, logo, chosen, showSession);
    }
}
