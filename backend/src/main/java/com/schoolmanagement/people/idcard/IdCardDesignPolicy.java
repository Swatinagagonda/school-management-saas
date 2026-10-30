package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.platform.school.IdCardDesign;
import com.schoolmanagement.platform.school.School;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The one place that decides what a school may choose for its ID cards, and
 * turns a saved choice into the template the cards are drawn from.
 *
 * <p>The design page lists what {@link #choices} offers; a save is checked by
 * {@link #check}; the cards and every preview are drawn from
 * {@link #template}. A subscription plan check -- say, custom colours only
 * on a paid plan -- goes in {@link #choices}, and the rest follows: nothing
 * else in the code knows the list (owner, 2026-10-30).
 */
@Component
public class IdCardDesignPolicy {

    /** A ready colour, as the page shows it, and the curves that suit it. */
    public record NamedColour(String name, String hex, Curves curves) {
    }

    /**
     * The two curves along the strip (owner, 2026-10-31). Green and yellow
     * suit navy, blue, black and brown; on green and teal a green line
     * disappears into the strip, and beside maroon or purple green and yellow
     * look loud -- those get gold and white. White goes beside the strip, gold
     * outside it: a white line against the card's pale body would vanish.
     */
    public enum Curves {
        GREEN_YELLOW(new Color(46, 158, 68), new Color(242, 183, 5)),
        GOLD_WHITE(Color.WHITE, new Color(212, 175, 55));

        final Color first;
        final Color second;

        Curves(Color first, Color second) {
            this.first = first;
            this.second = second;
        }

        /**
         * For a school's own colour, the pair that reads better against it:
         * green and yellow for blues, near-greys and browns; gold and white
         * for greens, teals, reds, pinks and purples, where green blends in or
         * clashes. Gives the same answer as the ready colours' own choice.
         */
        static Curves suiting(Color brand) {
            float[] hsb = Color.RGBtoHSB(brand.getRed(), brand.getGreen(), brand.getBlue(), null);
            float hue = hsb[0] * 360;
            float saturation = hsb[1];
            boolean grey = saturation < 0.25f;
            boolean blue = hue >= 190 && hue < 255;
            // Dark and muted orange-red to orange: a brown, not a red.
            boolean brown = hue >= 5 && hue < 50 && hsb[2] < 0.6f && saturation < 0.8f;
            return grey || blue || brown ? GREEN_YELLOW : GOLD_WHITE;
        }
    }

    /** What a school may choose from. */
    public record Choices(List<NamedColour> colours, boolean customColour, List<String> logoPositions,
                          List<String> fields, List<String> staffFields) {
    }

    /** A design as chosen on the page, before it is saved. No staff details given means all of them. */
    public record Chosen(String brandColour, String logoPosition, List<String> fields, List<String> staffFields) {

        public Chosen {
            staffFields = staffFields == null ? STAFF_FIELDS : List.copyOf(staffFields);
        }

        /** A design chosen before staff cards: every staff detail. */
        public Chosen(String brandColour, String logoPosition, List<String> fields) {
            this(brandColour, logoPosition, fields, null);
        }
    }

    /** What a child's card may show. */
    static final List<String> STUDENT_FIELDS = names(IdCardTemplate.Field.CLASS_SECTION,
            IdCardTemplate.Field.ROLL_NUMBER, IdCardTemplate.Field.BLOOD_GROUP, IdCardTemplate.Field.VALID_TILL);

    /** What a member of staff's card may show. Never their phone, address, date of birth, salary or Aadhaar. */
    static final List<String> STAFF_FIELDS = names(IdCardTemplate.Field.EMPLOYEE_ID,
            IdCardTemplate.Field.DEPARTMENT, IdCardTemplate.Field.BLOOD_GROUP, IdCardTemplate.Field.JOINING_DATE,
            IdCardTemplate.Field.VALID_TILL);

    private static List<String> names(IdCardTemplate.Field... fields) {
        return Arrays.stream(fields).map(Enum::name).toList();
    }

    /** White text on the band must reach at least this contrast (WCAG AA). */
    static final double MIN_CONTRAST = 4.5;

    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");

    static final List<NamedColour> COLOURS = List.of(
            new NamedColour("Navy", "#0D2B54", Curves.GREEN_YELLOW),
            new NamedColour("Maroon", "#7A1F2B", Curves.GOLD_WHITE),
            new NamedColour("Green", "#1E6B3A", Curves.GOLD_WHITE),
            new NamedColour("Royal blue", "#1D4ED8", Curves.GREEN_YELLOW),
            new NamedColour("Purple", "#5B21B6", Curves.GOLD_WHITE),
            new NamedColour("Teal", "#0F5E63", Curves.GOLD_WHITE),
            new NamedColour("Brown", "#6B3E1F", Curves.GREEN_YELLOW),
            new NamedColour("Black", "#111827", Curves.GREEN_YELLOW));

    /** Classic, navy, logo top right, every detail: what "Reset to default" brings back. */
    public static final Chosen DEFAULT = new Chosen("#0D2B54", IdCardTemplate.LogoPosition.HEADER_RIGHT.name(),
            STUDENT_FIELDS, STAFF_FIELDS);

    /** What this school may choose from. */
    public Choices choices(School school) {
        return new Choices(COLOURS, true,
                Arrays.stream(IdCardTemplate.LogoPosition.values()).map(Enum::name).toList(),
                STUDENT_FIELDS, STAFF_FIELDS);
    }

    /** Refuses anything this school may not choose, saying what is wrong. Returns it tidied. */
    public Chosen check(School school, Chosen chosen) {
        Choices choices = choices(school);
        String colour = chosen.brandColour() == null ? "" : chosen.brandColour().trim().toUpperCase(Locale.ROOT);
        if (!HEX.matcher(colour).matches()) {
            throw new BusinessRuleException("Choose a colour, such as #0D2B54.");
        }
        boolean ready = choices.colours().stream().anyMatch(c -> c.hex().equalsIgnoreCase(colour));
        if (!ready && !choices.customColour()) {
            throw new BusinessRuleException("Choose one of the ready colours.");
        }
        if (contrastWithWhite(colour) < MIN_CONTRAST) {
            throw new BusinessRuleException("This colour is too light: the white writing on the band would be hard to read. Choose a darker colour.");
        }
        if (chosen.logoPosition() == null || !choices.logoPositions().contains(chosen.logoPosition())) {
            throw new BusinessRuleException("Choose where the logo goes.");
        }
        List<String> fields = details(chosen.fields(), choices.fields(), "student");
        List<String> staffFields = details(chosen.staffFields(), choices.staffFields(), "staff");
        return new Chosen(colour, chosen.logoPosition(), fields, staffFields);
    }

    /** At least one, each one allowed, each once and in the order chosen. */
    private static List<String> details(List<String> chosen, List<String> allowed, String whose) {
        List<String> fields = chosen == null ? List.of() : new ArrayList<>(new LinkedHashSet<>(chosen));
        if (fields.isEmpty()) {
            throw new BusinessRuleException("Keep at least one detail on " + whose + " cards.");
        }
        for (String field : fields) {
            if (!allowed.contains(field)) {
                throw new BusinessRuleException("A " + whose + " card cannot show that detail.");
            }
        }
        return fields;
    }

    /** The school's cards: its saved design, or the default. */
    public IdCardTemplate template(School school) {
        IdCardDesign saved = school.getIdCardDesign();
        return saved == null ? template(DEFAULT)
                : template(new Chosen(saved.brandColour(), saved.logoPosition(), saved.fields(),
                        saved.staffFields().isEmpty() ? null : saved.staffFields()));
    }

    /** A design as chosen, for a preview before it is saved, or a saved one. */
    public IdCardTemplate template(Chosen chosen) {
        List<IdCardTemplate.Field> fields = chosen.fields().stream()
                .map(IdCardTemplate.Field::valueOf)
                .toList();
        List<IdCardTemplate.Field> staffFields = chosen.staffFields().stream()
                .map(IdCardTemplate.Field::valueOf)
                .toList();
        Color brand = Color.decode(chosen.brandColour());
        Curves curves = curvesFor(chosen.brandColour());
        return IdCardTemplate.CLASSIC
                .withBrand(brand)
                .withAccents(curves.first, curves.second)
                .withLogo(IdCardTemplate.LogoPosition.valueOf(chosen.logoPosition()))
                .withFields(fields)
                .withStaffFields(staffFields);
    }

    /** A ready colour's own curves; for a school's own colour, the pair that reads better against it. */
    static Curves curvesFor(String hex) {
        return COLOURS.stream().filter(c -> c.hex().equalsIgnoreCase(hex)).findFirst()
                .map(NamedColour::curves)
                .orElseGet(() -> Curves.suiting(Color.decode(hex)));
    }

    /** WCAG contrast of white text on this colour. */
    static double contrastWithWhite(String hex) {
        Color c = Color.decode(hex);
        double l = 0.2126 * channel(c.getRed()) + 0.7152 * channel(c.getGreen()) + 0.0722 * channel(c.getBlue());
        return 1.05 / (l + 0.05);
    }

    private static double channel(int value) {
        double v = value / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
}
