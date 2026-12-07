package com.schoolmanagement.people.idcard;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.idcard.IdCardDesignPolicy.Choices;
import com.schoolmanagement.people.idcard.IdCardDesignPolicy.Chosen;
import com.schoolmanagement.platform.school.IdCardDesign;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A school's own ID card design: read, save, reset to the default, and
 * preview before saving. What may be chosen is {@link IdCardDesignPolicy}'s
 * to say; this service keeps who changed it and when, and writes each change
 * to the audit log.
 */
@Service
public class IdCardDesignService {

    private static final Logger log = LoggerFactory.getLogger(IdCardDesignService.class);

    public static final String DESIGN_CHANGED = "ID_CARD_DESIGN_CHANGED";
    public static final String DESIGN_RESET = "ID_CARD_DESIGN_RESET";
    public static final String PICTURE_CHANGED = "ID_CARD_PICTURE_CHANGED";
    public static final String PICTURE_REMOVED = "ID_CARD_PICTURE_REMOVED";
    public static final String BACK_PICTURE_CHANGED = "ID_CARD_BACK_PICTURE_CHANGED";
    public static final String BACK_PICTURE_REMOVED = "ID_CARD_BACK_PICTURE_REMOVED";
    public static final String SIGNATURE_CHANGED = "ID_CARD_SIGNATURE_CHANGED";
    public static final String SIGNATURE_REMOVED = "ID_CARD_SIGNATURE_REMOVED";

    /**
     * The design page's view: the design in use, whether it is the default,
     * who last changed it, what may be chosen, and how the logo will print.
     */
    public record DesignView(String brandColour, String logoPosition, List<String> fields,
                             List<String> staffFields, String look, String staffLook, String staffBrandColour,
                             String staffLogoPosition, boolean back, boolean staffBack, boolean isDefault,
                             String changedByName, Instant changedAt, Choices choices,
                             IdCardService.LogoCheck logo, String studentPictureUrl, String staffPictureUrl,
                             String photoShape, String staffPhotoShape, String textSize, String staffTextSize,
                             String studentStyle, String staffStyle, String cardSignatureUrl,
                             String studentBackPictureUrl, String staffBackPictureUrl, String schoolName,
                             String staffSchoolName) {
    }

    /** The school's own card picture's bytes and type. */
    public record Picture(byte[] content, String contentType) {
    }

    private final SchoolRepository schools;
    private final UserRepository users;
    private final CurrentUser currentUser;
    private final AuditLogService audit;
    private final IdCardDesignPolicy policy;
    private final IdCardService idCards;
    private final com.schoolmanagement.common.storage.FileStorage files;
    private final com.schoolmanagement.common.storage.StoredFiles storedFiles;

    public IdCardDesignService(SchoolRepository schools, UserRepository users, CurrentUser currentUser,
                               AuditLogService audit, IdCardDesignPolicy policy, IdCardService idCards,
                               com.schoolmanagement.common.storage.FileStorage files,
                               com.schoolmanagement.common.storage.StoredFiles storedFiles) {
        this.files = files;
        this.storedFiles = storedFiles;
        this.schools = schools;
        this.users = users;
        this.currentUser = currentUser;
        this.audit = audit;
        this.policy = policy;
        this.idCards = idCards;
    }

    @Transactional(readOnly = true)
    public DesignView get() {
        return view(school());
    }

    @Transactional
    public DesignView save(Chosen chosen) {
        School school = school();
        Chosen checked = policy.check(school, chosen);
        return store(school, checked, DESIGN_CHANGED);
    }

    /** Back to Classic, navy, logo top right, every detail -- still recorded as a change, with who made it. */
    @Transactional
    public DesignView reset() {
        return store(school(), IdCardDesignPolicy.DEFAULT, DESIGN_RESET);
    }

    /**
     * One side of a card in a design that is not saved yet: a student's or a staff card, on the chosen person or
     * one picked for the purpose.
     */
    @Transactional(readOnly = true)
    public IdCardService.IdCardPreviewImage preview(Chosen chosen, BuiltInDesigns.Kind kind, UUID personId,
                                                    IdCardLayoutPdf.Side side) {
        return idCards.previewDesign(policy.check(school(), chosen), kind, personId, side);
    }

    /** "Try print": one sample card on A4, front and back, exactly as the cards will print in these choices. */
    @Transactional(readOnly = true)
    public byte[] tryPrint(Chosen chosen, BuiltInDesigns.Kind kind) {
        return idCards.tryPrint(policy.check(school(), chosen), kind);
    }

    // =====================================================================
    // Which look or saved style prints (owner, 2026-12-03: "Make default" on the design grid)
    // =====================================================================

    /** A ready-made look prints for this kind from now on, and no saved style does. The rest stays as saved. */
    @Transactional
    public DesignView makeLookDefault(BuiltInDesigns.Kind kind, String look) {
        School school = school();
        IdCardDesignPolicy.Look chosen;
        try {
            chosen = IdCardDesignPolicy.Look.valueOf(look);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BusinessRuleException("Choose a design: Classic, Modern upright, Modern sideways or My own picture.");
        }
        Chosen design = policy.check(school, current(school).withLook(kind, chosen));
        return setDefaultStyle(school, design, kind, null);
    }

    /** A saved style prints for this kind from now on (or, with null, the look does again). */
    @Transactional
    public DesignView makeStyleDefault(BuiltInDesigns.Kind kind, java.util.UUID style) {
        School school = school();
        return setDefaultStyle(school, current(school), kind, style == null ? null : style.toString());
    }

    /** A removed style no longer prints: the look prints again for the kind it was the default of. */
    @Transactional
    public void forgetStyle(java.util.UUID style) {
        School school = school();
        IdCardDesign saved = school.getIdCardDesign();
        if (saved == null) {
            return;
        }
        for (BuiltInDesigns.Kind kind : BuiltInDesigns.Kind.values()) {
            if (style.toString().equals(saved.styleFor(kind.name()))) {
                setDefaultStyle(school, current(school), kind, null);
            }
        }
    }

    private DesignView setDefaultStyle(School school, Chosen design, BuiltInDesigns.Kind kind, String style) {
        IdCardDesign saved = school.getIdCardDesign();
        User user = users.findById(currentUser.id()).orElseThrow();
        String student = kind == BuiltInDesigns.Kind.STUDENT ? style : saved == null ? null : saved.studentStyle();
        String staff = kind == BuiltInDesigns.Kind.STAFF ? style : saved == null ? null : saved.staffStyle();
        Map<String, Object> before = describe(current(school));
        keepBack(school, design, new IdCardDesign(design.brandColour(), design.logoPosition(), design.fields(),
                design.staffFields(), user.getId(), user.fullName(), Instant.now(), design.look(), design.staffLook(),
                design.staffBrandColour(), design.staffLogoPosition(), design.back(), design.staffBack(),
                saved == null ? null : saved.studentPicture(), saved == null ? null : saved.staffPicture(),
                design.photoShape(), design.staffPhotoShape(), design.textSize(), design.staffTextSize(), student, staff,
                saved == null ? null : saved.cardSignature()));
        schools.save(school);
        Map<String, Object> after = new LinkedHashMap<>(describe(design));
        after.put(kind == BuiltInDesigns.Kind.STAFF ? "staffStyle" : "studentStyle", style == null ? "none" : style);
        audit.record(DESIGN_CHANGED, "SCHOOL", school.getUuid().toString(), before, after);
        return view(school);
    }

    // =====================================================================
    // The school's own card picture (owner, 2026-12-03): one for student cards, one for staff cards
    // =====================================================================

    /**
     * Sets the picture for this kind of card: a PNG or JPEG up to 2 MB, checked by what it is (not its name),
     * re-saved so no hidden data (camera details, a GPS position) is kept, and stored with the school's own files.
     */
    @Transactional
    public DesignView uploadPicture(BuiltInDesigns.Kind kind, byte[] content) {
        com.schoolmanagement.common.storage.ImageType type = com.schoolmanagement.common.storage.ImageUpload
                .check(content, "card picture");
        if (type != com.schoolmanagement.common.storage.ImageType.PNG
                && type != com.schoolmanagement.common.storage.ImageType.JPEG) {
            throw new com.schoolmanagement.common.error.BusinessRuleException("The card picture must be a PNG or JPEG.");
        }
        var prepared = com.schoolmanagement.common.storage.ImagePreparer.prepare(content,
                com.schoolmanagement.common.storage.ImagePreparer.Use.CARD_PICTURE, "card picture");
        School school = school();
        String key = files.store(school.getId(), "idcardpictures", prepared.type().extension(), prepared.content());
        IdCardDesign saved = school.getIdCardDesign();
        String previous = saved == null ? null : saved.pictureFor(kind.name());
        writePicture(school, kind, key, current(school));
        storedFiles.replaced(school.getId(), key, previous);
        audit.record(PICTURE_CHANGED, "SCHOOL", school.getUuid().toString(), null, Map.of("kind", kind.name()));
        return view(school);
    }

    /** Removes the picture; cards that used it print in Classic from now on. */
    @Transactional
    public DesignView removePicture(BuiltInDesigns.Kind kind) {
        School school = school();
        IdCardDesign saved = school.getIdCardDesign();
        String previous = saved == null ? null : saved.pictureFor(kind.name());
        if (previous == null) {
            return view(school);
        }
        Chosen design = current(school);
        if (design.lookOf(kind) == IdCardDesignPolicy.Look.OWN_PICTURE) {
            design = design.withLook(kind, IdCardDesignPolicy.Look.CLASSIC);
        }
        writePicture(school, kind, null, design);
        storedFiles.removed(school.getId(), previous);
        audit.record(PICTURE_REMOVED, "SCHOOL", school.getUuid().toString(), Map.of("kind", kind.name()), null);
        return view(school);
    }

    /** The picture for this kind of card, or empty. Only ever this school's: read from its own files. */
    @Transactional(readOnly = true)
    public java.util.Optional<Picture> picture(BuiltInDesigns.Kind kind) {
        School school = school();
        IdCardDesign saved = school.getIdCardDesign();
        String key = saved == null ? null : saved.pictureFor(kind.name());
        if (key == null) {
            return java.util.Optional.empty();
        }
        return files.read(school.getId(), key).flatMap(bytes -> com.schoolmanagement.common.storage.ImageType
                .fromKey(key).map(t -> new Picture(bytes, t.contentType())));
    }

    // =====================================================================
    // A signature for ID cards only (owner, 2026-12-05, style editor step 6)
    // =====================================================================

    /**
     * Sets the signature the ID cards print: a PNG or JPEG up to 2 MB, checked by what it is (not its name), re-saved
     * as ink only on a see-through background so no hidden data is kept, and stored with the school's own files.
     * Without one, the cards print the principal's signature from the school's profile, as before.
     */
    @Transactional
    public DesignView uploadSignature(byte[] content) {
        com.schoolmanagement.common.storage.ImageType type = com.schoolmanagement.common.storage.ImageUpload
                .check(content, "signature");
        if (type != com.schoolmanagement.common.storage.ImageType.PNG
                && type != com.schoolmanagement.common.storage.ImageType.JPEG) {
            throw new com.schoolmanagement.common.error.BusinessRuleException("The signature must be a PNG or JPEG.");
        }
        var prepared = com.schoolmanagement.common.storage.ImagePreparer.prepare(content,
                com.schoolmanagement.common.storage.ImagePreparer.Use.SIGNATURE, "signature");
        School school = school();
        String key = files.store(school.getId(), "idcardsignature", prepared.type().extension(), prepared.content());
        IdCardDesign saved = school.getIdCardDesign();
        String previous = saved == null ? null : saved.cardSignature();
        writeSignature(school, key);
        storedFiles.replaced(school.getId(), key, previous);
        audit.record(SIGNATURE_CHANGED, "SCHOOL", school.getUuid().toString(), null, Map.of("signature", "ID cards"));
        return view(school);
    }

    /** Removes it; the cards go back to the principal's signature from the school's profile. */
    @Transactional
    public DesignView removeSignature() {
        School school = school();
        IdCardDesign saved = school.getIdCardDesign();
        String previous = saved == null ? null : saved.cardSignature();
        if (previous == null) {
            return view(school);
        }
        writeSignature(school, null);
        storedFiles.removed(school.getId(), previous);
        audit.record(SIGNATURE_REMOVED, "SCHOOL", school.getUuid().toString(), Map.of("signature", "ID cards"), null);
        return view(school);
    }

    /** The ID card signature, or empty. Only ever this school's: read from its own files. */
    @Transactional(readOnly = true)
    public java.util.Optional<Picture> signature() {
        School school = school();
        IdCardDesign saved = school.getIdCardDesign();
        String key = saved == null ? null : saved.cardSignature();
        if (key == null) {
            return java.util.Optional.empty();
        }
        return files.read(school.getId(), key).flatMap(bytes -> com.schoolmanagement.common.storage.ImageType
                .fromKey(key).map(t -> new Picture(bytes, t.contentType())));
    }

    private void writeSignature(School school, String key) {
        IdCardDesign s = school.getIdCardDesign();
        Chosen design = current(school);
        User user = users.findById(currentUser.id()).orElseThrow();
        keepBack(school, design, new IdCardDesign(design.brandColour(), design.logoPosition(), design.fields(),
                design.staffFields(), user.getId(), user.fullName(), Instant.now(), design.look(), design.staffLook(),
                design.staffBrandColour(), design.staffLogoPosition(), design.back(), design.staffBack(),
                s == null ? null : s.studentPicture(), s == null ? null : s.staffPicture(),
                design.photoShape(), design.staffPhotoShape(), design.textSize(), design.staffTextSize(),
                s == null ? null : s.studentStyle(), s == null ? null : s.staffStyle(), key));
        schools.save(school);
    }

    /**
     * Saves the design, keeping the back pictures as they are (they are uploaded and removed on their own), with the
     * school name's place as chosen.
     */
    private void keepBack(School school, Chosen design, IdCardDesign next) {
        school.setIdCardDesign(next.withBackPicturesOf(school.getIdCardDesign())
                .withSchoolNames(design.schoolName(), design.staffSchoolName()));
    }

    // =====================================================================
    // The school's own back picture (owner, 2026-12-06): one for student cards, one for staff cards
    // =====================================================================

    /**
     * Sets the picture for the back of this kind of card, with the same checks as the front picture: a PNG or JPEG up
     * to 2 MB, checked by what it is, re-saved so no hidden data is kept, stored with the school's own files.
     */
    @Transactional
    public DesignView uploadBackPicture(BuiltInDesigns.Kind kind, byte[] content) {
        com.schoolmanagement.common.storage.ImageType type = com.schoolmanagement.common.storage.ImageUpload
                .check(content, "back picture");
        if (type != com.schoolmanagement.common.storage.ImageType.PNG
                && type != com.schoolmanagement.common.storage.ImageType.JPEG) {
            throw new com.schoolmanagement.common.error.BusinessRuleException("The back picture must be a PNG or JPEG.");
        }
        var prepared = com.schoolmanagement.common.storage.ImagePreparer.prepare(content,
                com.schoolmanagement.common.storage.ImagePreparer.Use.CARD_PICTURE, "back picture");
        School school = school();
        String key = files.store(school.getId(), "idcardbackpictures", prepared.type().extension(), prepared.content());
        IdCardDesign saved = school.getIdCardDesign();
        String previous = saved == null ? null : saved.backPictureFor(kind.name());
        writeBackPicture(school, kind, key);
        storedFiles.replaced(school.getId(), key, previous);
        audit.record(BACK_PICTURE_CHANGED, "SCHOOL", school.getUuid().toString(), null, Map.of("kind", kind.name()));
        return view(school);
    }

    /** Removes it; backs that used it print plain from now on. */
    @Transactional
    public DesignView removeBackPicture(BuiltInDesigns.Kind kind) {
        School school = school();
        IdCardDesign saved = school.getIdCardDesign();
        String previous = saved == null ? null : saved.backPictureFor(kind.name());
        if (previous == null) {
            return view(school);
        }
        writeBackPicture(school, kind, null);
        storedFiles.removed(school.getId(), previous);
        audit.record(BACK_PICTURE_REMOVED, "SCHOOL", school.getUuid().toString(), Map.of("kind", kind.name()), null);
        return view(school);
    }

    /** The back picture for this kind of card, or empty. Only ever this school's: read from its own files. */
    @Transactional(readOnly = true)
    public java.util.Optional<Picture> backPicture(BuiltInDesigns.Kind kind) {
        School school = school();
        IdCardDesign saved = school.getIdCardDesign();
        String key = saved == null ? null : saved.backPictureFor(kind.name());
        if (key == null) {
            return java.util.Optional.empty();
        }
        return files.read(school.getId(), key).flatMap(bytes -> com.schoolmanagement.common.storage.ImageType
                .fromKey(key).map(t -> new Picture(bytes, t.contentType())));
    }

    private void writeBackPicture(School school, BuiltInDesigns.Kind kind, String key) {
        IdCardDesign saved = school.getIdCardDesign();
        IdCardDesign base = saved != null ? saved : storedDefault(school);
        String student = kind == BuiltInDesigns.Kind.STUDENT ? key : base.studentBackPicture();
        String staff = kind == BuiltInDesigns.Kind.STAFF ? key : base.staffBackPicture();
        school.setIdCardDesign(base.withBackPictures(student, staff));
        schools.save(school);
    }

    /** The design in use as a stored design, for a school that never saved one. */
    private IdCardDesign storedDefault(School school) {
        Chosen design = current(school);
        return new IdCardDesign(design.brandColour(), design.logoPosition(), design.fields(), design.staffFields(),
                null, null, null, design.look(), design.staffLook(), design.staffBrandColour(),
                design.staffLogoPosition(), design.back(), design.staffBack(), null, null, design.photoShape(),
                design.staffPhotoShape(), design.textSize(), design.staffTextSize(), null, null, null);
    }

    private void writePicture(School school, BuiltInDesigns.Kind kind, String key, Chosen design) {
        IdCardDesign saved = school.getIdCardDesign();
        User user = users.findById(currentUser.id()).orElseThrow();
        String student = kind == BuiltInDesigns.Kind.STUDENT ? key : saved == null ? null : saved.studentPicture();
        String staff = kind == BuiltInDesigns.Kind.STAFF ? key : saved == null ? null : saved.staffPicture();
        keepBack(school, design, new IdCardDesign(design.brandColour(), design.logoPosition(), design.fields(),
                design.staffFields(), user.getId(), user.fullName(), Instant.now(), design.look(), design.staffLook(),
                design.staffBrandColour(), design.staffLogoPosition(), design.back(), design.staffBack(), student, staff,
                design.photoShape(), design.staffPhotoShape(), design.textSize(), design.staffTextSize(),
                saved == null ? null : saved.studentStyle(), saved == null ? null : saved.staffStyle(),
                saved == null ? null : saved.cardSignature()));
        schools.save(school);
    }

    private DesignView store(School school, Chosen design, String action) {
        Map<String, Object> before = describe(current(school));
        User user = users.findById(currentUser.id()).orElseThrow();
        IdCardDesign kept = school.getIdCardDesign();
        // The school's own card pictures stay as they are: they are uploaded and removed on their own.
        keepBack(school, design, new IdCardDesign(design.brandColour(), design.logoPosition(), design.fields(),
                design.staffFields(), user.getId(), user.fullName(), Instant.now(), design.look(), design.staffLook(),
                design.staffBrandColour(), design.staffLogoPosition(), design.back(), design.staffBack(),
                kept == null ? null : kept.studentPicture(), kept == null ? null : kept.staffPicture(),
                design.photoShape(), design.staffPhotoShape(), design.textSize(), design.staffTextSize(),
                kept == null ? null : kept.studentStyle(), kept == null ? null : kept.staffStyle(),
                kept == null ? null : kept.cardSignature()));
        schools.save(school);
        audit.record(action, "SCHOOL", school.getUuid().toString(), before, describe(design));
        log.info("School {}: ID card design {} by user {}", school.getId(),
                action.equals(DESIGN_RESET) ? "reset" : "changed", user.getId());
        return view(school);
    }

    private DesignView view(School school) {
        Chosen design = current(school);
        IdCardDesign saved = school.getIdCardDesign();
        return new DesignView(design.brandColour(), design.logoPosition(), design.fields(), design.staffFields(),
                design.look(), design.staffLook(), design.staffBrandColour(), design.staffLogoPosition(),
                design.back(), design.staffBack(), design.equals(IdCardDesignPolicy.DEFAULT),
                saved == null ? null : saved.changedByName(), saved == null ? null : saved.changedAt(),
                policy.choices(school), idCards.logoCheck(),
                com.schoolmanagement.common.storage.ImageUpload.apiPath("/settings/id-card-design/picture/STUDENT",
                        saved == null ? null : saved.studentPicture()),
                com.schoolmanagement.common.storage.ImageUpload.apiPath("/settings/id-card-design/picture/STAFF",
                        saved == null ? null : saved.staffPicture()),
                design.photoShape(), design.staffPhotoShape(), design.textSize(), design.staffTextSize(),
                saved == null ? null : saved.studentStyle(), saved == null ? null : saved.staffStyle(),
                com.schoolmanagement.common.storage.ImageUpload.apiPath("/settings/id-card-design/signature",
                        saved == null ? null : saved.cardSignature()),
                com.schoolmanagement.common.storage.ImageUpload.apiPath("/settings/id-card-design/back-picture/STUDENT",
                        saved == null ? null : saved.studentBackPicture()),
                com.schoolmanagement.common.storage.ImageUpload.apiPath("/settings/id-card-design/back-picture/STAFF",
                        saved == null ? null : saved.staffBackPicture()),
                design.schoolName(), design.staffSchoolName());
    }

    private Chosen current(School school) {
        return policy.current(school);
    }

    private static Map<String, Object> describe(Chosen design) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("brandColour", design.brandColour());
        values.put("logoPosition", design.logoPosition());
        values.put("fields", design.fields());
        values.put("staffFields", design.staffFields());
        values.put("look", design.look());
        values.put("staffLook", design.staffLook());
        values.put("staffBrandColour", design.staffBrandColour());
        values.put("staffLogoPosition", design.staffLogoPosition());
        values.put("back", design.back());
        values.put("staffBack", design.staffBack());
        values.put("photoShape", design.photoShape());
        values.put("staffPhotoShape", design.staffPhotoShape());
        values.put("textSize", design.textSize());
        values.put("staffTextSize", design.staffTextSize());
        values.put("schoolName", design.schoolName());
        values.put("staffSchoolName", design.staffSchoolName());
        return values;
    }

    private School school() {
        Long schoolId = TenantContext.require();
        return schools.findById(schoolId).orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
    }
}
