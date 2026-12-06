package com.schoolmanagement.platform.school;

import java.time.Instant;
import java.util.List;

/**
 * A school's own ID card design, as saved (V40). Plain values, checked by
 * the ID card design policy when saved; this record only carries them.
 *
 * @param brandColour   "#RRGGBB", the band and the strip
 * @param logoPosition  HEADER_RIGHT or HEADER_LEFT
 * @param fields        the details under a child's name, in order
 * @param staffFields   the details on staff cards, in order; empty in a
 *                      design saved before staff cards, meaning all of them
 * @param changedById   who last saved it (a user's id), for "Last changed by"
 * @param changedByName their name as it was then
 * @param changedAt     when
 * @param look          the student cards' look (2026-11-30): CLASSIC, MODERN_UPRIGHT or MODERN_SIDEWAYS;
 *                      null in a design saved before, meaning Classic
 * @param staffLook     the staff cards' look, the same way
 * @param staffBrandColour  the staff cards' colour; null means the same as the student cards'
 * @param staffLogoPosition the staff cards' logo corner; null means the same as the student cards'
 * @param back          whether student cards print a back; null means no
 * @param staffBack     whether staff cards print a back; null means no
 * @param studentPicture the storage key of the school's own student card picture (2026-12-03); null for none
 * @param staffPicture   the same for staff cards
 * @param photoShape     student cards' photo, SQUARE or ROUND (2026-12-03); null means square
 * @param staffPhotoShape the same for staff cards
 * @param textSize       student cards' name and details, NORMAL or LARGE; null means normal
 * @param staffTextSize  the same for staff cards
 * @param studentStyle   the saved card style (V75) that prints on student cards, its id; null: the look above prints
 * @param staffStyle     the same for staff cards
 * @param cardSignature  the storage key of a signature uploaded for ID cards only (2026-12-05); null: the cards use the
 *                       principal's signature from the school's profile
 * @param studentBackPicture the storage key of the school's own picture for the back of student cards (2026-12-06);
 *                       null for none
 * @param staffBackPicture   the same for staff cards
 * @param schoolName     student cards' school name (2026-12-06): BESIDE the logo, or on its OWN_LINE, larger;
 *                       null means beside, as every card printed before
 * @param staffSchoolName the same for staff cards
 */
public record IdCardDesign(
        String brandColour,
        String logoPosition,
        List<String> fields,
        List<String> staffFields,
        Long changedById,
        String changedByName,
        Instant changedAt,
        String look,
        String staffLook,
        String staffBrandColour,
        String staffLogoPosition,
        Boolean back,
        Boolean staffBack,
        String studentPicture,
        String staffPicture,
        String photoShape,
        String staffPhotoShape,
        String textSize,
        String staffTextSize,
        String studentStyle,
        String staffStyle,
        String cardSignature,
        String studentBackPicture,
        String staffBackPicture,
        String schoolName,
        String staffSchoolName
) {
    public IdCardDesign {
        fields = fields == null ? List.of() : List.copyOf(fields);
        staffFields = staffFields == null ? List.of() : List.copyOf(staffFields);
    }

    /** A design as saved before the looks and back sides (2026-11-30): Classic, front only. */
    public IdCardDesign(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                        Long changedById, String changedByName, Instant changedAt) {
        this(brandColour, logoPosition, fields, staffFields, changedById, changedByName, changedAt,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    /** A design as saved before the school's own card pictures (2026-12-03). */
    public IdCardDesign(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                        Long changedById, String changedByName, Instant changedAt, String look, String staffLook,
                        String staffBrandColour, String staffLogoPosition, Boolean back, Boolean staffBack) {
        this(brandColour, logoPosition, fields, staffFields, changedById, changedByName, changedAt, look, staffLook,
                staffBrandColour, staffLogoPosition, back, staffBack, null, null);
    }

    /** A design as saved before the photo shape and text size (2026-12-03). */
    public IdCardDesign(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                        Long changedById, String changedByName, Instant changedAt, String look, String staffLook,
                        String staffBrandColour, String staffLogoPosition, Boolean back, Boolean staffBack,
                        String studentPicture, String staffPicture) {
        this(brandColour, logoPosition, fields, staffFields, changedById, changedByName, changedAt, look, staffLook,
                staffBrandColour, staffLogoPosition, back, staffBack, studentPicture, staffPicture, null, null, null, null);
    }

    /** A design as saved before a saved style could be the default (2026-12-03). */
    public IdCardDesign(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                        Long changedById, String changedByName, Instant changedAt, String look, String staffLook,
                        String staffBrandColour, String staffLogoPosition, Boolean back, Boolean staffBack,
                        String studentPicture, String staffPicture, String photoShape, String staffPhotoShape,
                        String textSize, String staffTextSize) {
        this(brandColour, logoPosition, fields, staffFields, changedById, changedByName, changedAt, look, staffLook,
                staffBrandColour, staffLogoPosition, back, staffBack, studentPicture, staffPicture, photoShape,
                staffPhotoShape, textSize, staffTextSize, null, null);
    }

    /** A design as saved before the ID card signature (2026-12-05). */
    public IdCardDesign(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                        Long changedById, String changedByName, Instant changedAt, String look, String staffLook,
                        String staffBrandColour, String staffLogoPosition, Boolean back, Boolean staffBack,
                        String studentPicture, String staffPicture, String photoShape, String staffPhotoShape,
                        String textSize, String staffTextSize, String studentStyle, String staffStyle) {
        this(brandColour, logoPosition, fields, staffFields, changedById, changedByName, changedAt, look, staffLook,
                staffBrandColour, staffLogoPosition, back, staffBack, studentPicture, staffPicture, photoShape,
                staffPhotoShape, textSize, staffTextSize, studentStyle, staffStyle, null);
    }

    /** A design as saved before the back pictures (2026-12-06). */
    public IdCardDesign(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                        Long changedById, String changedByName, Instant changedAt, String look, String staffLook,
                        String staffBrandColour, String staffLogoPosition, Boolean back, Boolean staffBack,
                        String studentPicture, String staffPicture, String photoShape, String staffPhotoShape,
                        String textSize, String staffTextSize, String studentStyle, String staffStyle,
                        String cardSignature) {
        this(brandColour, logoPosition, fields, staffFields, changedById, changedByName, changedAt, look, staffLook,
                staffBrandColour, staffLogoPosition, back, staffBack, studentPicture, staffPicture, photoShape,
                staffPhotoShape, textSize, staffTextSize, studentStyle, staffStyle, cardSignature, null, null);
    }

    /** A design as saved before the school name's place (2026-12-06): beside the logo. */
    public IdCardDesign(String brandColour, String logoPosition, List<String> fields, List<String> staffFields,
                        Long changedById, String changedByName, Instant changedAt, String look, String staffLook,
                        String staffBrandColour, String staffLogoPosition, Boolean back, Boolean staffBack,
                        String studentPicture, String staffPicture, String photoShape, String staffPhotoShape,
                        String textSize, String staffTextSize, String studentStyle, String staffStyle,
                        String cardSignature, String studentBackPicture, String staffBackPicture) {
        this(brandColour, logoPosition, fields, staffFields, changedById, changedByName, changedAt, look, staffLook,
                staffBrandColour, staffLogoPosition, back, staffBack, studentPicture, staffPicture, photoShape,
                staffPhotoShape, textSize, staffTextSize, studentStyle, staffStyle, cardSignature, studentBackPicture,
                staffBackPicture, null, null);
    }

    /** This design with the school name's place for each kind. */
    public IdCardDesign withSchoolNames(String student, String staff) {
        return new IdCardDesign(brandColour, logoPosition, fields, staffFields, changedById, changedByName, changedAt,
                look, staffLook, staffBrandColour, staffLogoPosition, back, staffBack, studentPicture, staffPicture,
                photoShape, staffPhotoShape, textSize, staffTextSize, studentStyle, staffStyle, cardSignature,
                studentBackPicture, staffBackPicture, student, staff);
    }

    /** The back picture for this kind of card ("STUDENT" or "STAFF"), or null. */
    public String backPictureFor(String kind) {
        return "STAFF".equals(kind) ? staffBackPicture : studentBackPicture;
    }

    /** This design with the back pictures of {@code kept} (they are uploaded and removed on their own). */
    public IdCardDesign withBackPicturesOf(IdCardDesign kept) {
        return withBackPictures(kept == null ? null : kept.studentBackPicture(), kept == null ? null : kept.staffBackPicture());
    }

    /** This design with these back pictures. */
    public IdCardDesign withBackPictures(String student, String staff) {
        return new IdCardDesign(brandColour, logoPosition, fields, staffFields, changedById, changedByName, changedAt,
                look, staffLook, staffBrandColour, staffLogoPosition, back, staffBack, studentPicture, staffPicture,
                photoShape, staffPhotoShape, textSize, staffTextSize, studentStyle, staffStyle, cardSignature, student,
                staff, schoolName, staffSchoolName);
    }

    /** The saved style that prints for this kind of card ("STUDENT" or "STAFF"), or null. */
    public String styleFor(String kind) {
        return "STAFF".equals(kind) ? staffStyle : studentStyle;
    }

    /** The picture for this kind of card ("STUDENT" or "STAFF"), or null. */
    public String pictureFor(String kind) {
        return "STAFF".equals(kind) ? staffPicture : studentPicture;
    }
}
