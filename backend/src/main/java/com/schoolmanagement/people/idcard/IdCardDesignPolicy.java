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

    /**
     * How a card looks (owner, 2026-11-30): Classic, the card printed before, front only; or one of our two Modern
     * looks, which may also print a back.
     */
    /** OWN_PICTURE (2026-12-03): the school's own card picture, standing, the details printed on top. */
    public enum Look { CLASSIC, MODERN_UPRIGHT, MODERN_SIDEWAYS, OWN_PICTURE }

    /** Photo shape and text size (owner, 2026-12-03), for the Modern looks and the school's own picture. */
    public static final String SQUARE = "SQUARE";
    public static final String ROUND = "ROUND";
    public static final String NORMAL = "NORMAL";
    public static final String LARGE = "LARGE";
    static final List<String> PHOTO_SHAPES = List.of(SQUARE, ROUND);
    static final List<String> TEXT_SIZES = List.of(NORMAL, LARGE);

    /** What a school may choose from. */
    public record Choices(List<NamedColour> colours, boolean customColour, List<String> logoPositions,
                          List<String> fields, List<String> staffFields, List<String> looks) {
    }

    /**
     * A design as chosen on the page, before it is saved: for student cards and, apart, for staff cards. Left out,
     * the staff details are all of them, the looks are Classic, the staff colour and logo corner are the student
     * cards', and no back prints.
     */
    public record Chosen(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                         String look, String staffLook, String staffBrandColour, String staffLogoPosition,
                         Boolean back, Boolean staffBack, String photoShape, String staffPhotoShape,
                         String textSize, String staffTextSize, String schoolName, String staffSchoolName) {

        public Chosen {
            staffFields = staffFields == null ? STAFF_FIELDS : List.copyOf(staffFields);
            look = look == null || look.isBlank() ? Look.CLASSIC.name() : look;
            staffLook = staffLook == null || staffLook.isBlank() ? Look.CLASSIC.name() : staffLook;
            staffBrandColour = staffBrandColour == null || staffBrandColour.isBlank() ? brandColour : staffBrandColour;
            staffLogoPosition = staffLogoPosition == null || staffLogoPosition.isBlank() ? logoPosition : staffLogoPosition;
            // Left out (a page or test from before the looks): no back.
            back = Boolean.TRUE.equals(back);
            staffBack = Boolean.TRUE.equals(staffBack);
            // Left out (2026-12-03): a square photo, normal text.
            photoShape = photoShape == null || photoShape.isBlank() ? SQUARE : photoShape;
            staffPhotoShape = staffPhotoShape == null || staffPhotoShape.isBlank() ? SQUARE : staffPhotoShape;
            textSize = textSize == null || textSize.isBlank() ? NORMAL : textSize;
            staffTextSize = staffTextSize == null || staffTextSize.isBlank() ? NORMAL : staffTextSize;
            // Left out (2026-12-06): the school name beside the logo, as before.
            schoolName = schoolName == null || schoolName.isBlank() ? BESIDE : schoolName;
            staffSchoolName = staffSchoolName == null || staffSchoolName.isBlank() ? BESIDE : staffSchoolName;
        }

        /** A design chosen before the school name's place: beside the logo. */
        public Chosen(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                      String look, String staffLook, String staffBrandColour, String staffLogoPosition,
                      Boolean back, Boolean staffBack, String photoShape, String staffPhotoShape,
                      String textSize, String staffTextSize) {
            this(brandColour, logoPosition, fields, staffFields, look, staffLook, staffBrandColour, staffLogoPosition,
                    back, staffBack, photoShape, staffPhotoShape, textSize, staffTextSize, null, null);
        }

        /** A design chosen before the photo shape and text size: a square photo, normal text. */
        public Chosen(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                      String look, String staffLook, String staffBrandColour, String staffLogoPosition,
                      Boolean back, Boolean staffBack) {
            this(brandColour, logoPosition, fields, staffFields, look, staffLook, staffBrandColour, staffLogoPosition,
                    back, staffBack, null, null, null, null);
        }

        /** A design chosen before the looks: Classic, front only, one colour and logo corner for both. */
        public Chosen(String brandColour, String logoPosition, List<String> fields, List<String> staffFields) {
            this(brandColour, logoPosition, fields, staffFields, null, null, null, null, false, false);
        }

        /** A design chosen before staff cards: every staff detail. */
        public Chosen(String brandColour, String logoPosition, List<String> fields) {
            this(brandColour, logoPosition, fields, null);
        }

        /** The look of this kind of card. */
        public Look lookOf(BuiltInDesigns.Kind kind) {
            return Look.valueOf(kind == BuiltInDesigns.Kind.STAFF ? staffLook : look);
        }

        /**
         * The same choices with another look for this kind, for one print (2026-11-30): picked on the Print tab.
         * Classic has no back, so choosing it there prints the front only.
         */
        public Chosen withLook(BuiltInDesigns.Kind kind, Look other) {
            boolean classic = other == Look.CLASSIC;
            return kind == BuiltInDesigns.Kind.STAFF
                    ? new Chosen(brandColour, logoPosition, fields, staffFields, look, other.name(), staffBrandColour,
                            staffLogoPosition, back, !classic && staffBack, photoShape, staffPhotoShape, textSize,
                            staffTextSize, schoolName, staffSchoolName)
                    : new Chosen(brandColour, logoPosition, fields, staffFields, other.name(), staffLook,
                            staffBrandColour, staffLogoPosition, !classic && back, staffBack, photoShape,
                            staffPhotoShape, textSize, staffTextSize, schoolName, staffSchoolName);
        }
    }

    /** A child's card's details as they always were: the default, and what "Reset to default" brings back. */
    static final List<String> STUDENT_FIELDS = names(IdCardTemplate.Field.CLASS_SECTION,
            IdCardTemplate.Field.ROLL_NUMBER, IdCardTemplate.Field.BLOOD_GROUP, IdCardTemplate.Field.VALID_TILL);

    /**
     * Everything a child's card may show (owner, 2026-12-06): the details above, then further ones from the child's
     * own record and their parents', each off until the school turns it on. Never Aadhaar, religion or money.
     */
    static final List<String> STUDENT_CHOICES = java.util.stream.Stream.concat(STUDENT_FIELDS.stream(),
            names(IdCardTemplate.Field.DATE_OF_BIRTH, IdCardTemplate.Field.ADMISSION_NUMBER, IdCardTemplate.Field.GENDER,
                    IdCardTemplate.Field.STUDENT_PHONE, IdCardTemplate.Field.FATHER_NAME, IdCardTemplate.Field.MOTHER_NAME,
                    IdCardTemplate.Field.PARENT_PHONE, IdCardTemplate.Field.EMERGENCY_CONTACT,
                    IdCardTemplate.Field.HOME_ADDRESS, IdCardTemplate.Field.ACADEMIC_YEAR).stream()).toList();

    /** Where the school name goes on an upright card (2026-12-06): beside the logo, or on its own line, larger. */
    static final String BESIDE = "BESIDE";
    static final String OWN_LINE = "OWN_LINE";
    static final java.util.Set<String> SCHOOL_NAMES = java.util.Set.of(BESIDE, OWN_LINE);

    /** The most details one card shows, so each stays readable. */
    static final int MAX_DETAILS = 6;

    /** A member of staff's card's details as they always were: the default, and what "Reset to default" brings back. */
    static final List<String> STAFF_FIELDS = names(IdCardTemplate.Field.EMPLOYEE_ID,
            IdCardTemplate.Field.DEPARTMENT, IdCardTemplate.Field.BLOOD_GROUP, IdCardTemplate.Field.JOINING_DATE,
            IdCardTemplate.Field.VALID_TILL);

    /**
     * Everything a member of staff's card may show (owner, 2026-12-06): the details above, then further ones from
     * their record, each off until the school turns it on. Never salary, money or Aadhaar.
     */
    static final List<String> STAFF_CHOICES = java.util.stream.Stream.concat(STAFF_FIELDS.stream(),
            names(IdCardTemplate.Field.DATE_OF_BIRTH, IdCardTemplate.Field.STAFF_PHONE, IdCardTemplate.Field.EMAIL,
                    IdCardTemplate.Field.QUALIFICATION, IdCardTemplate.Field.STAFF_TYPE, IdCardTemplate.Field.HOME_ADDRESS,
                    IdCardTemplate.Field.ACADEMIC_YEAR).stream()).toList();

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
                STUDENT_CHOICES, STAFF_CHOICES, Arrays.stream(Look.values()).map(Enum::name).toList());
    }

    /** Refuses anything this school may not choose, saying what is wrong. Returns it tidied. */
    public Chosen check(School school, Chosen chosen) {
        Choices choices = choices(school);
        String colour = colour(chosen.brandColour(), choices);
        String staffColour = colour(chosen.staffBrandColour(), choices);
        logo(chosen.logoPosition(), choices);
        logo(chosen.staffLogoPosition(), choices);
        List<String> fields = details(chosen.fields(), choices.fields(), "student");
        List<String> staffFields = details(chosen.staffFields(), choices.staffFields(), "staff");
        Look look = look(chosen.look());
        Look staffLook = look(chosen.staffLook());
        if ((chosen.back() && look == Look.CLASSIC) || (chosen.staffBack() && staffLook == Look.CLASSIC)) {
            throw new BusinessRuleException("Classic prints on the front only. Choose a Modern design to print the back.");
        }
        IdCardDesign saved = school == null ? null : school.getIdCardDesign();
        if (look == Look.OWN_PICTURE && (saved == null || saved.studentPicture() == null)) {
            throw new BusinessRuleException("Upload your own student card picture first.");
        }
        if (staffLook == Look.OWN_PICTURE && (saved == null || saved.staffPicture() == null)) {
            throw new BusinessRuleException("Upload your own staff card picture first.");
        }
        for (String shape : List.of(chosen.photoShape(), chosen.staffPhotoShape())) {
            if (!PHOTO_SHAPES.contains(shape)) {
                throw new BusinessRuleException("Choose a photo shape: square or round.");
            }
        }
        for (String size : List.of(chosen.textSize(), chosen.staffTextSize())) {
            if (!TEXT_SIZES.contains(size)) {
                throw new BusinessRuleException("Choose a text size: normal or large.");
            }
        }
        for (String place : List.of(chosen.schoolName(), chosen.staffSchoolName())) {
            if (!SCHOOL_NAMES.contains(place)) {
                throw new BusinessRuleException("Choose where the school name goes: beside the logo or on its own line.");
            }
        }
        return new Chosen(colour, chosen.logoPosition(), fields, staffFields, look.name(), staffLook.name(),
                staffColour, chosen.staffLogoPosition(), chosen.back(), chosen.staffBack(), chosen.photoShape(),
                chosen.staffPhotoShape(), chosen.textSize(), chosen.staffTextSize(), chosen.schoolName(),
                chosen.staffSchoolName());
    }

    private static String colour(String chosen, Choices choices) {
        String colour = chosen == null ? "" : chosen.trim().toUpperCase(Locale.ROOT);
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
        return colour;
    }

    private static void logo(String position, Choices choices) {
        if (position == null || !choices.logoPositions().contains(position)) {
            throw new BusinessRuleException("Choose where the logo goes.");
        }
    }

    private static Look look(String look) {
        try {
            return Look.valueOf(look);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BusinessRuleException("Choose a design: Classic, Modern upright, Modern sideways or My own picture.");
        }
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
        if (fields.size() > MAX_DETAILS) {
            throw new BusinessRuleException("A card can show up to " + MAX_DETAILS + " details, so each stays readable. "
                    + "Untick one on " + whose + " cards, then try again.");
        }
        return fields;
    }

    /** The school's choices as saved, or the default. A design saved before the looks reads as Classic. */
    public Chosen current(School school) {
        IdCardDesign saved = school.getIdCardDesign();
        return saved == null ? DEFAULT
                : new Chosen(saved.brandColour(), saved.logoPosition(), saved.fields(),
                        saved.staffFields().isEmpty() ? null : saved.staffFields(), saved.look(), saved.staffLook(),
                        saved.staffBrandColour(), saved.staffLogoPosition(), Boolean.TRUE.equals(saved.back()),
                        Boolean.TRUE.equals(saved.staffBack()), saved.photoShape(), saved.staffPhotoShape(),
                        saved.textSize(), saved.staffTextSize(), saved.schoolName(), saved.staffSchoolName());
    }

    /** The school's cards: its saved design, or the default. */
    public IdCardTemplate template(School school) {
        return template(current(school));
    }

    /** Classic for this kind of card: staff cards in their own colour and logo corner. */
    public IdCardTemplate template(Chosen chosen, BuiltInDesigns.Kind kind) {
        return kind == BuiltInDesigns.Kind.STAFF
                ? template(new Chosen(chosen.staffBrandColour(), chosen.staffLogoPosition(), chosen.fields(),
                        chosen.staffFields()))
                : template(chosen);
    }

    /** A Modern look for this kind of card, drawn from the choices; null for Classic, which has its own drawing. */
    public CardLayout layout(Chosen chosen, BuiltInDesigns.Kind kind) {
        Look look = chosen.lookOf(kind);
        if (look == Look.CLASSIC) {
            return null;
        }
        boolean staff = kind == BuiltInDesigns.Kind.STAFF;
        String colour = staff ? chosen.staffBrandColour() : chosen.brandColour();
        Color accent = curvesFor(colour).first;
        BuiltInDesigns.Style style = new BuiltInDesigns.Style(colour,
                String.format("#%02X%02X%02X", accent.getRed(), accent.getGreen(), accent.getBlue()),
                IdCardTemplate.LogoPosition.HEADER_LEFT.name().equals(staff ? chosen.staffLogoPosition() : chosen.logoPosition()),
                staff ? chosen.staffFields() : chosen.fields(), staff ? chosen.staffBack() : chosen.back(),
                ROUND.equals(staff ? chosen.staffPhotoShape() : chosen.photoShape()),
                LARGE.equals(staff ? chosen.staffTextSize() : chosen.textSize()),
                OWN_LINE.equals(staff ? chosen.staffSchoolName() : chosen.schoolName()));
        CardLayout layout = switch (look) {
            case MODERN_UPRIGHT -> BuiltInDesigns.upright(kind, style);
            case MODERN_SIDEWAYS -> BuiltInDesigns.sideways(kind, style);
            case OWN_PICTURE -> BuiltInDesigns.ownPicture(kind, style);
            case CLASSIC -> null;
        };
        return layout == null ? null : BuiltInDesigns.shaped(layout, style);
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
