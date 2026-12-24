package com.schoolmanagement.people.idcard;

import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffCardLinks;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * ID cards as a PDF: one child, everyone studying in a section, one member of
 * staff, or all the staff.
 *
 * <p>Only a child who is studying here now, or someone who works here now
 * (on leave included), gets a card. Everything is read through the
 * tenant-filtered repositories, so another school's student, section or
 * staff member is simply not found.
 */
@Service
public class IdCardService {

    private static final Logger log = LoggerFactory.getLogger(IdCardService.class);

    /** The PDF, the name to save it under, and how many cards it holds. */
    /**
     * How long a printed card is valid (owner, 2026-12-03), chosen on the Print tab: to the session's end, or a year
     * or two from today. It changes only the "Valid till" date printed on the card.
     */
    public enum ValidFor {
        SESSION, ONE_YEAR, TWO_YEARS;

        /** The Print tab's word, or the session when none is given. */
        public static ValidFor of(String value) {
            if (value == null || value.isBlank()) {
                return SESSION;
            }
            try {
                return valueOf(value);
            } catch (IllegalArgumentException e) {
                throw new BusinessRuleException("Choose how long the cards are valid: this session, 1 year or 2 years.");
            }
        }
    }

    /** {@code twoSided} (2026-12-06): fronts and backs on alternate pages, to print on both sides of the paper. */
    /**
     * How the cards come out (owner, 2026-12-11, from sdev's ID card maker): A4 sheets to cut (as before), a PVC card
     * printer (one card to a card-sized page), PNG or JPG pictures (one per side, in a zip), or one PDF per card (zip).
     */
    public enum Output {
        SHEETS, PVC, PNG, JPG, PDF_EACH;

        public static Output of(String value) {
            if (value == null || value.isBlank()) {
                return SHEETS;
            }
            try {
                return valueOf(value.strip().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new BusinessRuleException("Choose A4 sheets, a PVC card printer, PNG or JPG pictures, or a PDF per card.");
            }
        }
    }

    public record IdCardFile(String fileName, byte[] pdf, int cards, boolean twoSided, int withoutPhoto) {

        public IdCardFile(String fileName, byte[] pdf, int cards) {
            this(fileName, pdf, cards, false, 0);
        }

        public IdCardFile(String fileName, byte[] pdf, int cards, boolean twoSided) {
            this(fileName, pdf, cards, twoSided, 0);
        }
    }

    /** A picture of the cards before they are downloaded or printed; {@code withoutPhoto}: how many have no photo. */
    public record IdCardPreviewImage(byte[] png, int cards, int pages, boolean twoSided, int withoutPhoto) {

        public IdCardPreviewImage(byte[] png, int cards, int pages) {
            this(png, cards, pages, false, 0);
        }
    }

    /**
     * The front of a made-up sample card in a design (2026-12-06), for the Print tab: a ready-made design or one of the
     * school's card styles, as {@code look} names it (null: the one that prints unless another is picked).
     */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewLook(BuiltInDesigns.Kind kind, String look) {
        Printing printing = printing(kind, look);
        IdCardPdf.School parts = partsFor(kind, ValidFor.SESSION);
        IdCardPdf.Card card = sample(kind);
        IdCardPreview.Picture picture = printing.layout() == null
                ? IdCardPreview.ofCard(IdCardPdf.write(designs.template(printing.chosen(), kind), parts, List.of(card)))
                : IdCardPreview.ofFirstPage(IdCardLayoutPdf.single(printing.layout(), parts, card, IdCardLayoutPdf.Side.FRONT));
        return new IdCardPreviewImage(picture.png(), 1, picture.pages());
    }

    /** One child's card, as a picture. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForStudent(UUID studentId) {
        IdCardFile file = forStudent(studentId);
        IdCardPreview.Picture picture = firstCard(BuiltInDesigns.Kind.STUDENT, file.pdf());
        return new IdCardPreviewImage(picture.png(), file.cards(), picture.pages(), file.twoSided(), file.withoutPhoto());
    }

    /** One member of staff's card, as a picture. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForStaffMember(UUID staffId) {
        IdCardFile file = forStaffMember(staffId);
        IdCardPreview.Picture picture = firstCard(BuiltInDesigns.Kind.STAFF, file.pdf());
        return new IdCardPreviewImage(picture.png(), file.cards(), picture.pages(), file.twoSided(), file.withoutPhoto());
    }

    /** The first page of all the staff's cards, as a picture. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForAllStaff() {
        return previewForAllStaff(null);
    }

    /** As above, in a look picked on the Print tab; null for the saved look. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForAllStaff(String look) {
        return previewForAllStaff(look, ValidFor.SESSION);
    }

    /** As above, valid for as long as chosen on the Print tab. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForAllStaff(String look, ValidFor validFor) {
        IdCardFile file = forAllStaff(look, validFor);
        IdCardPreview.Picture picture = IdCardPreview.ofFirstPage(file.pdf());
        return new IdCardPreviewImage(picture.png(), file.cards(), picture.pages(), file.twoSided(), file.withoutPhoto());
    }

    /** The first page of a section's cards, as a picture. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForSection(UUID sectionId) {
        return previewForSection(sectionId, null);
    }

    /** As above, in a look picked on the Print tab; null for the saved look. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForSection(UUID sectionId, String look) {
        return previewForSection(sectionId, look, ValidFor.SESSION);
    }

    /** As above, valid for as long as chosen on the Print tab. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForSection(UUID sectionId, String look, ValidFor validFor) {
        IdCardFile file = forSection(sectionId, look, validFor);
        IdCardPreview.Picture picture = IdCardPreview.ofFirstPage(file.pdf());
        return new IdCardPreviewImage(picture.png(), file.cards(), picture.pages(), file.twoSided(), file.withoutPhoto());
    }

    // =====================================================================
    // The whole school at once, and "Ready to print?" (owner, 2026-12-11: ID card management arranged for schools)

    /** Every student studying this session, class by class (lowest first), section by section, by roll number. */
    private List<IdCardPdf.Card> wholeSchool() {
        AcademicSession session = sessions.findByCurrentTrue()
                .orElseThrow(() -> new BusinessRuleException("There is no current session, so no class has students yet."));
        List<IdCardPdf.Card> cards = enrollments.findEnrolledInSession(session.getId()).stream()
                .filter(e -> !e.getStudent().isDeleted() && e.getStudent().getStatus() == StudentStatus.ACTIVE)
                .sorted(Comparator.comparingInt((Enrollment e) -> e.getSchoolClass().getNumericLevel())
                        .thenComparing(e -> e.getSchoolClass().getName(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(e -> e.getSection().getName(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(e -> e.getRollNumber() == null ? "" : e.getRollNumber(), Comparator.comparingInt(String::length)
                                .thenComparing(Comparator.naturalOrder()))
                        .thenComparing(e -> e.getStudent().fullName(), String.CASE_INSENSITIVE_ORDER))
                .map(e -> card(e.getStudent(), e))
                .toList();
        if (cards.isEmpty()) {
            throw new BusinessRuleException("No students are studying here this session.");
        }
        return cards;
    }

    /** Every student's card in one file, class by class (owner, 2026-12-11: "Print the whole school"). */
    @Transactional(readOnly = true)
    public IdCardFile forWholeSchool(String look, ValidFor validFor, Output output) {
        List<IdCardPdf.Card> cards = wholeSchool();
        Printing printing = printing(BuiltInDesigns.Kind.STUDENT, look);
        log.info("{} ID cards for the whole school as {}", cards.size(), output);
        if (output != Output.SHEETS) {
            return produce(BuiltInDesigns.Kind.STUDENT, printing, cards, validFor, output, "id-cards-whole-school");
        }
        byte[] pdf = print(BuiltInDesigns.Kind.STUDENT, printing, cards, validFor);
        return new IdCardFile("id-cards-whole-school.pdf", pdf, cards.size(), twoSided(printing), withoutPhoto(cards));
    }

    /** The first sheet of the whole school's cards, and the totals, without making every page just to look. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForWholeSchool(String look, ValidFor validFor) {
        List<IdCardPdf.Card> cards = wholeSchool();
        Printing printing = printing(BuiltInDesigns.Kind.STUDENT, look);
        int perSheet = 9;
        byte[] first = print(BuiltInDesigns.Kind.STUDENT, printing, cards.subList(0, Math.min(perSheet, cards.size())), validFor);
        IdCardPreview.Picture picture = IdCardPreview.ofFirstPage(first);
        boolean twoSided = twoSided(printing);
        int sheets = (cards.size() + perSheet - 1) / perSheet;
        return new IdCardPreviewImage(picture.png(), cards.size(), twoSided ? sheets * 2 : sheets, twoSided, withoutPhoto(cards));
    }

    /**
     * "Ready to print?" (owner, 2026-12-11): how many students studying this session and how many working staff have
     * no photo yet, so the office can add them before printing.
     */
    public record Readiness(int students, int studentsWithoutPhoto, int staff, int staffWithoutPhoto) {
    }

    @Transactional(readOnly = true)
    public Readiness readiness() {
        int students = 0;
        int studentsWithout = 0;
        java.util.Optional<AcademicSession> session = sessions.findByCurrentTrue();
        if (session.isPresent()) {
            for (Enrollment e : enrollments.findEnrolledInSession(session.get().getId())) {
                if (!e.getStudent().isDeleted() && e.getStudent().getStatus() == StudentStatus.ACTIVE) {
                    students++;
                    if (e.getStudent().getPhotoUrl() == null || e.getStudent().getPhotoUrl().isBlank()) {
                        studentsWithout++;
                    }
                }
            }
        }
        List<Staff> staff = working();
        int staffWithout = (int) staff.stream().filter(s -> s.getPhotoUrl() == null || s.getPhotoUrl().isBlank()).count();
        return new Readiness(students, studentsWithout, staff.size(), staffWithout);
    }

    /** Whether the school's logo will print well on every card. */
    public enum LogoCheck {
        OK, MISSING, LOW_QUALITY
    }

    /** A logo whose shorter side is below this prints blurry at the card's size. */
    static final int LOGO_MIN_PIXELS = 200;

    /**
     * One side of a card in a design that may not be saved yet, for the design page: the chosen person's card, or
     * -- none chosen -- a made-up sample (2026-12-06: never a real child or member of staff unless picked).
     */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewDesign(IdCardDesignPolicy.Chosen chosen, BuiltInDesigns.Kind kind, UUID personId,
                                            IdCardLayoutPdf.Side side) {
        Loaded school = loaded();
        IdCardPdf.Card card = personId == null ? sample(kind) : person(kind, personId);
        CardLayout layout = designs.layout(chosen, kind);
        if (layout == null) {
            if (side == IdCardLayoutPdf.Side.BACK) {
                throw new BusinessRuleException("Classic prints on the front only.");
            }
            byte[] pdf = IdCardPdf.write(designs.template(chosen, kind), partsFor(kind, ValidFor.SESSION), List.of(card));
            IdCardPreview.Picture picture = IdCardPreview.ofCard(pdf);
            return new IdCardPreviewImage(picture.png(), 1, picture.pages());
        }
        if (side == IdCardLayoutPdf.Side.BACK && layout.back() == null) {
            throw new BusinessRuleException("The back side is off.");
        }
        IdCardPreview.Picture picture = IdCardPreview.ofFirstPage(IdCardLayoutPdf.single(layout, partsFor(kind, ValidFor.SESSION),
                card, side));
        return new IdCardPreviewImage(picture.png(), 1, picture.pages());
    }

    /** "Try print": one sample card on A4 in these choices, front and back. */
    @Transactional(readOnly = true)
    public byte[] tryPrint(IdCardDesignPolicy.Chosen chosen, BuiltInDesigns.Kind kind) {
        return print(kind, chosen, List.of(sample(kind)));
    }

    private IdCardPdf.Card person(BuiltInDesigns.Kind kind, UUID id) {
        if (kind == BuiltInDesigns.Kind.STAFF) {
            return card(staffRepository.findByUuid(id)
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(() -> ResourceNotFoundException.of("Staff", id)));
        }
        Student student = students.findByUuid(id)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", id));
        Enrollment now = enrollments.findCurrentForStudents(List.of(student.getId())).stream().findFirst().orElse(null);
        return card(student, now);
    }

    /** Whether the logo is there, and big enough to print sharp. */
    @Transactional(readOnly = true)
    public LogoCheck logoCheck() {
        byte[] logo = loaded().parts().logo();
        if (logo == null) {
            return LogoCheck.MISSING;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(logo));
            if (image == null) {
                return LogoCheck.MISSING;
            }
            return Math.min(image.getWidth(), image.getHeight()) < LOGO_MIN_PIXELS ? LogoCheck.LOW_QUALITY : LogoCheck.OK;
        } catch (IOException e) {
            return LogoCheck.MISSING;
        }
    }

    /**
     * The sample student on a preview or a "Try print" (2026-12-06): made up from end to end -- a made-up name, no photo
     * (the plain placeholder prints), made-up details -- never a real child of the school.
     */
    private static IdCardPdf.Card sampleStudent() {
        return new IdCardPdf.Card("Student Name", null, sampleDetails(), null, false);
    }

    /** The same for staff: a made-up member of staff, with a sample code to show where the real one prints. */
    private static IdCardPdf.Card sampleStaffCard() {
        java.util.Map<IdCardTemplate.Field, String> details = new java.util.EnumMap<>(SAMPLE_STAFF_MORE);
        details.put(IdCardTemplate.Field.EMPLOYEE_ID, "EMP-001");
        details.put(IdCardTemplate.Field.DEPARTMENT, "Science");
        details.put(IdCardTemplate.Field.BLOOD_GROUP, "O+");
        details.put(IdCardTemplate.Field.JOINING_DATE, "01-06-2024");
        details.put(IdCardTemplate.Field.VALID_TILL, "31-03-2027");
        return new IdCardPdf.Card("Staff Name", "Teacher", details, null, true, "SAMPLE CARD");
    }

    /** A made-up child's details, when the school has no children yet. */
    private static java.util.Map<IdCardTemplate.Field, String> sampleDetails() {
        java.util.Map<IdCardTemplate.Field, String> details = new java.util.EnumMap<>(SAMPLE_MORE);
        details.put(IdCardTemplate.Field.CLASS_SECTION, "Class 5 – A");
        details.put(IdCardTemplate.Field.ROLL_NUMBER, "12");
        details.put(IdCardTemplate.Field.BLOOD_GROUP, "B+");
        return details;
    }

    private final com.schoolmanagement.people.guardian.StudentGuardianRepository guardians;

    private final StudentRepository students;
    private final SectionRepository sections;
    private final EnrollmentRepository enrollments;
    private final AcademicSessionRepository sessions;
    private final SchoolRepository schools;
    private final FileStorage files;
    private final IdCardDesignPolicy designs;
    private final StaffRepository staffRepository;
    private final StaffCardLinks cardLinks;
    private final com.schoolmanagement.platform.school.SchoolClock clock;
    private final IdCardStyleRepository styles;
    private final tools.jackson.databind.ObjectMapper json;

    public IdCardService(StudentRepository students, SectionRepository sections, EnrollmentRepository enrollments,
                         AcademicSessionRepository sessions, SchoolRepository schools, FileStorage files,
                         IdCardDesignPolicy designs, StaffRepository staffRepository, StaffCardLinks cardLinks,
                         com.schoolmanagement.platform.school.SchoolClock clock, IdCardStyleRepository styles,
                         tools.jackson.databind.ObjectMapper json,
                         com.schoolmanagement.people.guardian.StudentGuardianRepository guardians) {
        this.guardians = guardians;
        this.clock = clock;
        this.styles = styles;
        this.json = json;
        this.cardLinks = cardLinks;
        this.designs = designs;
        this.staffRepository = staffRepository;
        this.students = students;
        this.sections = sections;
        this.enrollments = enrollments;
        this.sessions = sessions;
        this.schools = schools;
        this.files = files;
    }

    @Transactional(readOnly = true)
    public IdCardFile forStudent(UUID studentId) {
        Student student = students.findByUuid(studentId)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        if (student.getStatus() != StudentStatus.ACTIVE) {
            throw new BusinessRuleException("Only a student who is studying here gets an ID card. "
                    + name(student) + " " + why(student.getStatus()) + ".");
        }
        Enrollment now = enrollments.findCurrentForStudents(List.of(student.getId())).stream()
                .findFirst().orElse(null);
        byte[] pdf = print(BuiltInDesigns.Kind.STUDENT, List.of(card(student, now)));
        log.info("ID card for student {}", student.getId());
        return new IdCardFile("id-card-" + fileSafe(student.getAdmissionNumber()) + ".pdf", pdf, 1,
                twoSided(printing(BuiltInDesigns.Kind.STUDENT, null)));
    }

    @Transactional(readOnly = true)
    public IdCardFile forSection(UUID sectionId) {
        return forSection(sectionId, null);
    }

    /** A section's cards in a look picked on the Print tab; null for the saved look. */
    @Transactional(readOnly = true)
    public IdCardFile forSection(UUID sectionId, String look) {
        return forSection(sectionId, look, ValidFor.SESSION);
    }

    /** As above, valid for as long as chosen on the Print tab. */
    @Transactional(readOnly = true)
    public IdCardFile forSection(UUID sectionId, String look, ValidFor validFor) {
        return forSection(sectionId, look, validFor, Output.SHEETS);
    }

    /** As above, in the chosen output (owner, 2026-12-11): A4 sheets, a PVC printer, pictures, or a PDF per card. */
    @Transactional(readOnly = true)
    public IdCardFile forSection(UUID sectionId, String look, ValidFor validFor, Output output) {
        Section section = sections.findByUuid(sectionId)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Section", sectionId));
        String group = section.getSchoolClass().getName() + " " + section.getName();
        AcademicSession session = sessions.findByCurrentTrue()
                .orElseThrow(() -> new BusinessRuleException("There is no current session, so no class has students yet."));
        List<IdCardPdf.Card> cards = enrollments.findEnrolledInSection(section.getId(), session.getId()).stream()
                .filter(e -> !e.getStudent().isDeleted() && e.getStudent().getStatus() == StudentStatus.ACTIVE)
                .map(e -> card(e.getStudent(), e))
                .toList();
        if (cards.isEmpty()) {
            throw new BusinessRuleException("No students are studying in " + group + " this session.");
        }
        Printing printing = printing(BuiltInDesigns.Kind.STUDENT, look);
        if (output != Output.SHEETS) {
            log.info("{} ID cards for section {} as {}", cards.size(), section.getId(), output);
            return produce(BuiltInDesigns.Kind.STUDENT, printing, cards, validFor, output, "id-cards-" + fileSafe(group));
        }
        byte[] pdf = print(BuiltInDesigns.Kind.STUDENT, printing, cards, validFor);
        log.info("{} ID cards for section {}", cards.size(), section.getId());
        return new IdCardFile("id-cards-" + fileSafe(group) + ".pdf", pdf, cards.size(), twoSided(printing),
                withoutPhoto(cards));
    }

    @Transactional(readOnly = true)
    public IdCardFile forStaffMember(UUID staffId) {
        Staff member = staffRepository.findByUuid(staffId)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff", staffId));
        if (!member.getStatus().isCurrentlyEmployed()) {
            throw new BusinessRuleException("Only someone who works here gets an ID card. "
                    + name(member) + " " + why(member.getStatus()) + ".");
        }
        byte[] pdf = print(BuiltInDesigns.Kind.STAFF, List.of(card(member)));
        log.info("ID card for staff {}", member.getId());
        return new IdCardFile("staff-id-card-" + fileSafe(member.getEmployeeNumber()) + ".pdf", pdf, 1,
                twoSided(printing(BuiltInDesigns.Kind.STAFF, null)));
    }

    /** Everyone working here, on leave included, by name. */
    @Transactional(readOnly = true)
    public IdCardFile forAllStaff() {
        return forAllStaff(null);
    }

    /** Everyone working here, in a look picked on the Print tab; null for the saved look. */
    @Transactional(readOnly = true)
    public IdCardFile forAllStaff(String look) {
        return forAllStaff(look, ValidFor.SESSION);
    }

    /** As above, valid for as long as chosen on the Print tab. */
    @Transactional(readOnly = true)
    public IdCardFile forAllStaff(String look, ValidFor validFor) {
        return forAllStaff(look, validFor, Output.SHEETS);
    }

    /** As above, in the chosen output (owner, 2026-12-11). */
    @Transactional(readOnly = true)
    public IdCardFile forAllStaff(String look, ValidFor validFor, Output output) {
        List<IdCardPdf.Card> cards = working().stream().map(this::card).toList();
        if (cards.isEmpty()) {
            throw new BusinessRuleException("No staff are working here yet.");
        }
        Printing printing = printing(BuiltInDesigns.Kind.STAFF, look);
        if (output != Output.SHEETS) {
            log.info("{} staff ID cards as {}", cards.size(), output);
            return produce(BuiltInDesigns.Kind.STAFF, printing, cards, validFor, output, "staff-id-cards");
        }
        byte[] pdf = print(BuiltInDesigns.Kind.STAFF, printing, cards, validFor);
        log.info("{} staff ID cards", cards.size());
        return new IdCardFile("staff-id-cards.pdf", pdf, cards.size(), twoSided(printing), withoutPhoto(cards));
    }

    // =====================================================================
    // The look that prints (2026-11-30): Classic as before, or a Modern look with its back.

    /**
     * What prints for this kind (2026-12-03): the look or saved style picked on the Print tab ("STYLE:<id>" for a saved
     * one); none picked, the school's default saved style if it has one, else its saved look. A null layout is
     * Classic, which has its own drawing.
     */
    private record Printing(IdCardDesignPolicy.Chosen chosen, CardLayout layout) {
    }

    /** Whether a style uses the school's own front or back picture for its kind, and that picture is not there. */
    private boolean pictureMissing(IdCardStyle style, com.schoolmanagement.platform.school.IdCardDesign design) {
        IdCardStyleOptions o = json.readValue(style.getOptions(), IdCardStyleOptions.class);
        String kind = style.getKind().name();
        boolean front = "PICTURE".equals(o.background()) && (design == null || design.pictureFor(kind) == null);
        boolean back = o.back() && "PICTURE".equals(o.backBackground())
                && (design == null || design.backPictureFor(kind) == null);
        return front || back;
    }

    /** How many of these cards have no photo (2026-12-06): said before printing. */
    private static int withoutPhoto(List<IdCardPdf.Card> cards) {
        return (int) cards.stream().filter(c -> c.photo() == null || c.photo().length == 0).count();
    }

    /** Whether this printout has a back for every card. */
    private static boolean twoSided(Printing printing) {
        return printing.layout() != null && printing.layout().back() != null;
    }

    private Printing printing(BuiltInDesigns.Kind kind, String look) {
        if (look != null && look.startsWith("STYLE:")) {
            UUID id;
            try {
                id = UUID.fromString(look.substring("STYLE:".length()));
            } catch (IllegalArgumentException e) {
                throw new BusinessRuleException("Choose one of the school's card styles.");
            }
            return stylePrinting(kind, id).orElseThrow(() -> ResourceNotFoundException.of("Card style", id));
        }
        if (look == null || look.isBlank()) {
            Long schoolId = TenantContext.require();
            com.schoolmanagement.platform.school.IdCardDesign design = schools.findById(schoolId)
                    .map(School::getIdCardDesign).orElse(null);
            String byDefault = design == null ? null : design.styleFor(kind.name());
            if (byDefault != null) {
                Optional<Printing> style = stylePrinting(kind, UUID.fromString(byDefault));
                if (style.isPresent()) {
                    return style.get();
                }
            }
        }
        IdCardDesignPolicy.Chosen chosen = chosenFor(kind, look);
        return new Printing(chosen, designs.layout(chosen, kind));
    }

    /**
     * One of this school's saved styles for this kind of card, ready to print; empty when there is none such. A style
     * copied from a ready-made design is drawn by that design (owner, 2026-12-11, "ok a"), else by its own layout.
     */
    private Optional<Printing> stylePrinting(BuiltInDesigns.Kind kind, UUID id) {
        return styles.findByUuid(id)
                .filter(s -> java.util.Objects.equals(s.getSchoolId(), TenantContext.require()) && s.getKind() == kind)
                .map(s -> printingOf(kind, json.readValue(s.getOptions(), IdCardStyleOptions.class)));
    }

    private Printing printingOf(BuiltInDesigns.Kind kind, IdCardStyleOptions options) {
        // Drawn by hand in the free designer (2026-12-11): it prints exactly as placed.
        if (options.layout() != null) {
            return new Printing(loaded().chosen(), options.layout());
        }
        // Made from a template (2026-12-12): the template, in this card's colours, details, photo and back.
        if (options.base() != null && StarterTemplates.known(options.base())) {
            return new Printing(loaded().chosen(), StarterTemplates.layout(options.base(), kind, options));
        }
        if (drawnAsStyle(options)) {
            return new Printing(loaded().chosen(), IdCardStyleRenderer.layout(kind, options));
        }
        IdCardDesignPolicy.Chosen chosen = fromStyle(loaded().chosen(), kind, options);
        return new Printing(chosen, designs.layout(chosen, kind));
    }

    /**
     * Drawn by the style maker: a style of its own, or a copy of My own picture -- the style maker draws the same
     * picture layout and can also print the school's name and logo on top (owner, 2026-12-11: "where is the school
     * name?"), which the ready-made picture design cannot.
     */
    private static boolean drawnAsStyle(IdCardStyleOptions options) {
        return options.base() == null || IdCardDesignPolicy.Look.OWN_PICTURE.name().equals(options.base());
    }

    /**
     * The school's design with this kind's choices taken from a style copied from a ready-made design: its design,
     * main colour, logo side, details, photo shape, back (never on Classic) and school name. The other kind's
     * choices stay as the school saved them.
     */
    static IdCardDesignPolicy.Chosen fromStyle(IdCardDesignPolicy.Chosen school, BuiltInDesigns.Kind kind,
                                               IdCardStyleOptions o) {
        String look = o.base();
        String logo = "LEFT".equals(o.logoPosition()) ? "HEADER_LEFT" : "HEADER_RIGHT";
        String shape = "ROUND".equals(o.photoShape()) ? "ROUND" : IdCardDesignPolicy.SQUARE;
        boolean back = !IdCardDesignPolicy.Look.CLASSIC.name().equals(look) && Boolean.TRUE.equals(o.back());
        if (kind == BuiltInDesigns.Kind.STAFF) {
            return new IdCardDesignPolicy.Chosen(school.brandColour(), school.logoPosition(), school.fields(),
                    o.details().isEmpty() ? school.staffFields() : o.details(), school.look(), look, o.mainColour(), logo,
                    school.back(), back, school.photoShape(), shape, school.textSize(), school.staffTextSize(),
                    school.schoolName(), o.schoolName());
        }
        return new IdCardDesignPolicy.Chosen(o.mainColour(), logo, o.details().isEmpty() ? school.fields() : o.details(),
                school.staffFields(), look, school.staffLook(), school.staffBrandColour(), school.staffLogoPosition(),
                back, school.staffBack(), shape, school.staffPhotoShape(), school.textSize(), school.staffTextSize(),
                o.schoolName(), school.staffSchoolName());
    }

    /**
     * The style editor's live preview (2026-12-03): one side of a sample card in these options, checked first. Saves
     * nothing; the sample is made up, never a real child or member of staff.
     */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewStyle(BuiltInDesigns.Kind kind, IdCardStyleOptions options, IdCardLayoutPdf.Side side) {
        IdCardStyleOptions checked = IdCardStylePolicy.check(kind, options);
        if (checked.layout() != null) {
            return layoutPreview(kind, checked.layout(), side);
        }
        if (checked.base() != null && StarterTemplates.known(checked.base())) {
            return layoutPreview(kind, StarterTemplates.layout(checked.base(), kind, checked), side);
        }
        if (!drawnAsStyle(checked)) {
            // Copied from a ready-made design: the preview is that design, in the style's choices, on a sample.
            return previewDesign(fromStyle(loaded().chosen(), kind, checked), kind, null, side);
        }
        CardLayout layout = IdCardStyleRenderer.layout(kind, checked);
        if (side == IdCardLayoutPdf.Side.BACK && layout.back() == null) {
            throw new BusinessRuleException("The back side is off.");
        }
        IdCardPreview.Picture picture = IdCardPreview.ofFirstPage(IdCardLayoutPdf.single(layout,
                partsFor(kind, ValidFor.SESSION), sample(kind), side));
        return new IdCardPreviewImage(picture.png(), 1, picture.pages());
    }

    private IdCardPreviewImage layoutPreview(BuiltInDesigns.Kind kind, CardLayout layout, IdCardLayoutPdf.Side side) {
        if (side == IdCardLayoutPdf.Side.BACK && layout.back() == null) {
            throw new BusinessRuleException("The back side is off.");
        }
        IdCardPreview.Picture picture = IdCardPreview.ofFirstPage(IdCardLayoutPdf.single(layout,
                partsFor(kind, ValidFor.SESSION), sample(kind), side));
        return new IdCardPreviewImage(picture.png(), 1, picture.pages());
    }

    /**
     * Where the free designer starts (owner, 2026-12-11): a ready-made Modern design or the school's own picture, in
     * the school's saved colours and details, or a blank card with just the photo and the name. Classic has no
     * hand-movable drawing, so it is not offered.
     */
    @Transactional(readOnly = true)
    public CardLayout starter(BuiltInDesigns.Kind kind, String from) {
        String start = from == null ? "BLANK_UPRIGHT" : from;
        // One of the twenty ready templates (owner, 2026-12-11), in the school's own colour for this kind of card.
        if (StarterTemplates.known(start)) {
            IdCardDesignPolicy.Chosen chosen = loaded().chosen();
            return StarterTemplates.layout(start, kind,
                    kind == BuiltInDesigns.Kind.STAFF ? chosen.staffBrandColour() : chosen.brandColour());
        }
        if (start.startsWith("BLANK")) {
            boolean sideways = start.equals("BLANK_SIDEWAYS");
            double w = sideways ? CardLayout.LONG : CardLayout.SHORT;
            double h = sideways ? CardLayout.SHORT : CardLayout.LONG;
            List<CardLayout.Layer> front = sideways
                    ? List.of(new CardLayout.Layer("photo", CardLayout.Type.PHOTO, "Photo", 4, 12, 24, 30, null, null, null,
                            "#0D2B54", 0.4, 2.5, 0, null, false, null, "RECT", false, false),
                    BuiltInDesigns.field("Name", CardLayout.Field.NAME, 31, 14, w - 34, 7, 11, "#111827", true, "LEFT"))
                    : List.of(new CardLayout.Layer("photo", CardLayout.Type.PHOTO, "Photo", (w - 26) / 2, 16, 26, 32, null,
                            null, null, "#0D2B54", 0.4, 2.5, 0, null, false, null, "RECT", false, false),
                    BuiltInDesigns.field("Name", CardLayout.Field.NAME, 3, 52, w - 6, 7, 11, "#111827", true, "CENTER"));
            return new CardLayout(w, h, 3, "#FFFFFF", front, null);
        }
        IdCardDesignPolicy.Look look;
        try {
            look = IdCardDesignPolicy.Look.valueOf(start);
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Start from Modern upright, Modern sideways, My own picture or a blank card.");
        }
        if (look == IdCardDesignPolicy.Look.CLASSIC) {
            throw new BusinessRuleException("Classic cannot be moved about by hand. Start from a Modern design or a blank card.");
        }
        CardLayout layout = designs.layout(loaded().chosen().withLook(kind, look), kind);
        if (layout == null) {
            throw new BusinessRuleException("That design cannot be moved about by hand.");
        }
        return layout;
    }

    /**
     * A card made from a template, laid out item by item so it can be moved about by hand (owner, 2026-12-12: "Move
     * items by hand" in its Edit). Saves nothing.
     */
    @Transactional(readOnly = true)
    public CardLayout layoutOf(BuiltInDesigns.Kind kind, IdCardStyleOptions options) {
        IdCardStyleOptions checked = IdCardStylePolicy.check(kind, options);
        if (checked.base() != null && StarterTemplates.known(checked.base())) {
            return stableIds(StarterTemplates.layout(checked.base(), kind, checked));
        }
        // The ready-made designs too (owner, 2026-12-12: "make same as template"): laid out item by item from the
        // style's choices, exactly as they print; Classic redrawn item by item.
        IdCardDesignPolicy.Look look;
        try {
            look = IdCardDesignPolicy.Look.valueOf(String.valueOf(checked.base()));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Only a card made from a template or a ready-made design can be moved about by hand this way.");
        }
        IdCardDesignPolicy.Chosen chosen = fromStyle(loaded().chosen(), kind, checked);
        CardLayout layout;
        if (look == IdCardDesignPolicy.Look.CLASSIC) {
            layout = ClassicLayout.layout(kind, designs.template(chosen, kind), checked.secondColour());
        } else if (look == IdCardDesignPolicy.Look.OWN_PICTURE && "PICTURE".equals(checked.background())) {
            // My own picture as it prints today: the picture, the school's name on it when chosen, in its colour.
            layout = IdCardStyleRenderer.layout(kind, checked);
        } else {
            layout = designs.layout(chosen, kind);
            String accent = layout.front().stream().filter(l -> "Band edge".equals(l.name())).map(CardLayout.Layer::fill)
                    .findFirst().orElse(null);
            if (checked.secondColour() != null && accent != null) {
                layout = recoloured(layout, accent, checked.secondColour());
            }
        }
        return stableIds(layout);
    }

    /** The second colour chosen, in place of the look's own accent. */
    private static CardLayout recoloured(CardLayout layout, String from, String to) {
        java.util.function.UnaryOperator<List<CardLayout.Layer>> side = layers -> layers == null ? null : layers.stream()
                .map(l -> from.equalsIgnoreCase(l.fill()) ? new CardLayout.Layer(l.id(), l.type(), l.name(), l.x(), l.y(),
                        l.w(), l.h(), l.text(), l.field(), to, l.stroke(), l.strokeWidth(), l.radius(), l.size(), l.color(),
                        l.bold(), l.align(), l.shape(), l.hidden(), l.locked(), l.rotation(), l.italic(), l.underline(),
                        l.font(), l.icon()) : l)
                .toList();
        return new CardLayout(layout.widthMm(), layout.heightMm(), layout.cornerMm(), layout.background(),
                side.apply(layout.front()), side.apply(layout.back()), layout.font());
    }

    /**
     * Ids from the items' names, the same every time (2026-12-12): the designer draws a card again after a colour or
     * detail changes and keeps what was moved by hand, matching items by id.
     */
    static CardLayout stableIds(CardLayout layout) {
        java.util.function.Function<List<CardLayout.Layer>, List<CardLayout.Layer>> side = layers -> {
            if (layers == null) {
                return null;
            }
            java.util.Map<String, Integer> seen = new java.util.HashMap<>();
            List<CardLayout.Layer> out = new java.util.ArrayList<>();
            for (CardLayout.Layer l : layers) {
                String base = l.name() == null || l.name().isBlank() ? l.type().name() : l.name();
                int n = seen.merge(base, 1, Integer::sum);
                String id = n == 1 ? base : base + " " + n;
                out.add(new CardLayout.Layer(id, l.type(), l.name(), l.x(), l.y(), l.w(), l.h(), l.text(), l.field(),
                        l.fill(), l.stroke(), l.strokeWidth(), l.radius(), l.size(), l.color(), l.bold(), l.align(),
                        l.shape(), l.hidden(), l.locked(), l.rotation(), l.italic(), l.underline(), l.font(), l.icon()));
            }
            return out;
        };
        return new CardLayout(layout.widthMm(), layout.heightMm(), layout.cornerMm(), layout.background(),
                side.apply(layout.front()), side.apply(layout.back()), layout.font());
    }

    /** The ready templates, for the designer's gallery (owner, 2026-12-11). */
    public List<StarterTemplates.Template> templates() {
        return StarterTemplates.ALL;
    }

    /** A small picture of a template's front on a made-up sample card, for the gallery. Saves nothing. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage starterPreview(BuiltInDesigns.Kind kind, String from) {
        return layoutPreview(kind, starter(kind, from), IdCardLayoutPdf.Side.FRONT);
    }

    /** "Try print" for a saved style: one sample card on A4, front and back. Saves nothing. */
    @Transactional(readOnly = true)
    public byte[] tryPrintStyle(UUID id) {
        IdCardStyle style = styles.findByUuid(id)
                .filter(s -> java.util.Objects.equals(s.getSchoolId(), TenantContext.require()))
                .orElseThrow(() -> ResourceNotFoundException.of("Card style", id));
        return print(style.getKind(), printing(style.getKind(), "STYLE:" + id), List.of(sample(style.getKind())),
                ValidFor.SESSION);
    }

    /** The cards in the school's saved choices for this kind. */
    private byte[] print(BuiltInDesigns.Kind kind, List<IdCardPdf.Card> cards) {
        return print(kind, printing(kind, null), cards, ValidFor.SESSION);
    }

    private byte[] print(BuiltInDesigns.Kind kind, IdCardDesignPolicy.Chosen chosen, List<IdCardPdf.Card> cards) {
        return print(kind, new Printing(chosen, designs.layout(chosen, kind)), cards, ValidFor.SESSION);
    }

    private byte[] print(BuiltInDesigns.Kind kind, Printing printing, List<IdCardPdf.Card> cards, ValidFor validFor) {
        IdCardPdf.School parts = partsFor(kind, validFor);
        CardLayout layout = printing.layout();
        return layout == null
                ? IdCardPdf.write(designs.template(printing.chosen(), kind), parts, cards)
                : IdCardLayoutPdf.sheets(layout, parts, cards,
                        kind == BuiltInDesigns.Kind.STAFF ? "Staff ID cards" : "Student ID cards");
    }

    /** The first card of a printout, as a picture, wherever the look puts it. */
    private IdCardPreview.Picture firstCard(BuiltInDesigns.Kind kind, byte[] pdf) {
        CardLayout layout = printing(kind, null).layout();
        if (layout == null) {
            return IdCardPreview.ofCard(pdf);
        }
        float[] slot = IdCardLayoutPdf.firstSlot(layout);
        return IdCardPreview.ofArea(pdf, slot[0], slot[1], slot[2], slot[3]);
    }

    /** The looks that print unless another is picked: for the Print tab's dropdowns. */
    /** And whether the school has its own card picture for each (2026-12-03), so the Print tab offers that look. */
    public record SavedLooks(String student, String staff, boolean studentPicture, boolean staffPicture,
                             List<StyleChoice> styles, String studentStyle, String staffStyle) {
    }

    /** A saved card style, for the Print tab's Look dropdown (its value: "STYLE:<id>"). */
    /** {@code pictureMissing} (2026-12-06): it uses the school's own front or back picture, which was removed. */
    public record StyleChoice(UUID id, String kind, String name, boolean pictureMissing) {
    }

    @Transactional(readOnly = true)
    public SavedLooks savedLooks() {
        IdCardDesignPolicy.Chosen chosen = loaded().chosen();
        Long schoolId = TenantContext.require();
        com.schoolmanagement.platform.school.IdCardDesign design = schools.findById(schoolId)
                .map(School::getIdCardDesign).orElse(null);
        return new SavedLooks(chosen.look(), chosen.staffLook(), design != null && design.studentPicture() != null,
                design != null && design.staffPicture() != null,
                styles.findAllByOrderByKindAscNameAsc().stream()
                        .map(s -> new StyleChoice(s.getUuid(), s.getKind().name(), s.getName(), pictureMissing(s, design)))
                        .toList(),
                design == null ? null : design.studentStyle(), design == null ? null : design.staffStyle());
    }

    /** The saved choices, with the look picked on the Print tab for this print. */
    private IdCardDesignPolicy.Chosen chosenFor(BuiltInDesigns.Kind kind, String look) {
        IdCardDesignPolicy.Chosen chosen = loaded().chosen();
        if (look == null || look.isBlank()) {
            return chosen;
        }
        try {
            return chosen.withLook(kind, IdCardDesignPolicy.Look.valueOf(look));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("Choose a design: Classic, Modern upright, Modern sideways, My own picture or one of "
                    + "your card styles.");
        }
    }

    /**
     * The school's details for this kind of card: its own card picture, if it has one, and the "Valid till" date --
     * the session's end, or one or two years from today (2026-12-03).
     */
    private IdCardPdf.School partsFor(BuiltInDesigns.Kind kind, ValidFor validFor) {
        Long schoolId = TenantContext.require();
        School school = schools.findById(schoolId).orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
        IdCardPdf.School parts = parts(school);
        com.schoolmanagement.platform.school.IdCardDesign design = school.getIdCardDesign();
        byte[] picture = Optional.ofNullable(design == null ? null : design.pictureFor(kind.name()))
                .flatMap(key -> files.read(schoolId, key))
                .orElse(null);
        byte[] backPicture = Optional.ofNullable(design == null ? null : design.backPictureFor(kind.name()))
                .flatMap(key -> files.read(schoolId, key))
                .orElse(null);
        java.time.LocalDate validTill = switch (validFor == null ? ValidFor.SESSION : validFor) {
            case SESSION -> parts.validTill();
            case ONE_YEAR -> clock.today().plusYears(1);
            case TWO_YEARS -> clock.today().plusYears(2);
        };
        return new IdCardPdf.School(parts.name(), parts.address(), parts.phone(), parts.logo(), parts.signature(),
                parts.session(), validTill, picture, backPicture);
    }

    private IdCardPdf.Card sample(BuiltInDesigns.Kind kind) {
        return kind == BuiltInDesigns.Kind.STAFF ? sampleStaff() : sampleStudent();
    }

    private static IdCardPdf.Card sampleStaff() {
        return sampleStaffCard();
    }

    // =====================================================================

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    private List<Staff> working() {
        return Stream.of(StaffStatus.ACTIVE, StaffStatus.ON_LEAVE)
                .flatMap(status -> staffRepository.findAllByStatusAndDeletedAtIsNullOrderByFirstNameAscLastNameAsc(status).stream())
                .sorted(Comparator.comparing(Staff::getFirstName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Staff::getLastName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * A member of staff's card: only what the school may show. Never their
     * phone, home address, date of birth, salary or Aadhaar -- this is the
     * one place staff details reach a card, and it reads none of those. The
     * QR code holds only the link to the verify page with the card's secret
     * code; reprinting keeps it, only a new card changes it.
     */
    private IdCardPdf.Card card(Staff member) {
        Map<IdCardTemplate.Field, Optional<String>> details = new EnumMap<>(IdCardTemplate.Field.class);
        details.put(IdCardTemplate.Field.EMPLOYEE_ID, Optional.ofNullable(member.getEmployeeNumber()));
        details.put(IdCardTemplate.Field.DEPARTMENT, Optional.ofNullable(member.getDepartment()));
        details.put(IdCardTemplate.Field.BLOOD_GROUP, Optional.ofNullable(member.getBloodGroup()));
        details.put(IdCardTemplate.Field.JOINING_DATE, Optional.ofNullable(member.getJoiningDate()).map(DAY::format));
        byte[] photo = Optional.ofNullable(member.getPhotoUrl())
                .flatMap(key -> files.read(TenantContext.require(), key))
                .orElse(null);
        // Their further details (2026-12-06), each printed only if the school chose it.
        details.put(IdCardTemplate.Field.DATE_OF_BIRTH, Optional.ofNullable(member.getDateOfBirth()).map(DAY::format));
        details.put(IdCardTemplate.Field.STAFF_PHONE, Optional.ofNullable(blankToNull(member.getPhone())));
        details.put(IdCardTemplate.Field.EMAIL, Optional.ofNullable(blankToNull(member.getEmail())));
        details.put(IdCardTemplate.Field.QUALIFICATION, Optional.ofNullable(blankToNull(member.getQualification())));
        details.put(IdCardTemplate.Field.STAFF_TYPE, Optional.ofNullable(member.getStaffType()).map(t -> switch (t.name()) {
            case "TEACHING" -> "Teaching";
            case "NON_TEACHING" -> "Non-teaching";
            default -> t.name().charAt(0) + t.name().substring(1).toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        }));
        details.put(IdCardTemplate.Field.HOME_ADDRESS, Optional.ofNullable(blankToNull(String.join(", ",
                Stream.of(member.getAddress(), member.getCity()).filter(p -> p != null && !p.isBlank())
                        .map(String::strip).toList()))));
        return IdCardPdf.Card.staff(name(member), blankToNull(member.getDesignation()), details, photo,
                cardLinks.forCard(member));
    }

    /** Made-up further details for a preview's sample staff card. */
    private static final java.util.Map<IdCardTemplate.Field, String> SAMPLE_STAFF_MORE = java.util.Map.of(
            IdCardTemplate.Field.DATE_OF_BIRTH, "20-05-1988", IdCardTemplate.Field.STAFF_PHONE, "98450 00002",
            IdCardTemplate.Field.EMAIL, "teacher@example.com", IdCardTemplate.Field.QUALIFICATION, "M.Sc., B.Ed.",
            IdCardTemplate.Field.STAFF_TYPE, "Teaching", IdCardTemplate.Field.HOME_ADDRESS, "4 Temple Street, Mysuru");

    private IdCardPdf.Card card(Student student, Enrollment now) {
        return card(student, now, false);
    }

    /**
     * A child's card. The further details (2026-12-06) come from the child's record and their parents': the father
     * and mother by relationship; the parent phone from the main contact; the emergency contact from the parent marked
     * so, else the main contact. Each prints only if the school chose it. A sample for a preview gets made-up further
     * details, never the real child's.
     */
    private IdCardPdf.Card card(Student student, Enrollment now, boolean sample) {
        String placed = now == null ? null : now.getSchoolClass().getName() + " – " + now.getSection().getName();
        String roll = now == null ? null : blankToNull(now.getRollNumber());
        byte[] photo = Optional.ofNullable(student.getPhotoUrl())
                .flatMap(key -> files.read(TenantContext.require(), key))
                .orElse(null);
        java.util.Map<IdCardTemplate.Field, String> details = new java.util.EnumMap<>(IdCardTemplate.Field.class);
        put(details, IdCardTemplate.Field.CLASS_SECTION, placed);
        put(details, IdCardTemplate.Field.ROLL_NUMBER, roll);
        put(details, IdCardTemplate.Field.BLOOD_GROUP, blankToNull(student.getBloodGroup()));
        if (sample) {
            details.putAll(SAMPLE_MORE);
        } else {
            more(details, student);
        }
        return new IdCardPdf.Card(name(student), null, details, photo, false);
    }

    /** Made-up further details for a preview's sample card. */
    private static final java.util.Map<IdCardTemplate.Field, String> SAMPLE_MORE = java.util.Map.of(
            IdCardTemplate.Field.DATE_OF_BIRTH, "15-08-2014", IdCardTemplate.Field.ADMISSION_NUMBER, "ADM-2024-017",
            IdCardTemplate.Field.GENDER, "Female", IdCardTemplate.Field.STUDENT_PHONE, "98450 00000",
            IdCardTemplate.Field.FATHER_NAME, "Ramesh Kumar", IdCardTemplate.Field.MOTHER_NAME, "Lakshmi Kumar",
            IdCardTemplate.Field.PARENT_PHONE, "98450 00001",
            IdCardTemplate.Field.EMERGENCY_CONTACT, "Lakshmi Kumar (Mother) 98450 00001",
            IdCardTemplate.Field.HOME_ADDRESS, "12 Lake Road, Mysuru");

    private void more(java.util.Map<IdCardTemplate.Field, String> details, Student student) {
        put(details, IdCardTemplate.Field.DATE_OF_BIRTH,
                student.getDateOfBirth() == null ? null : DAY.format(student.getDateOfBirth()));
        put(details, IdCardTemplate.Field.ADMISSION_NUMBER, blankToNull(student.getAdmissionNumber()));
        put(details, IdCardTemplate.Field.GENDER, student.getGender() == null ? null
                : student.getGender().name().charAt(0) + student.getGender().name().substring(1).toLowerCase(java.util.Locale.ROOT));
        put(details, IdCardTemplate.Field.STUDENT_PHONE, blankToNull(student.getPhone()));
        put(details, IdCardTemplate.Field.HOME_ADDRESS, blankToNull(String.join(", ",
                Stream.of(student.getAddress(), student.getCity()).filter(p -> p != null && !p.isBlank())
                        .map(String::strip).toList())));
        List<com.schoolmanagement.people.guardian.StudentGuardian> parents = guardians.findByStudentId(student.getId())
                .stream().filter(g -> !g.getGuardian().isDeleted()).toList();
        parents.stream().filter(g -> g.getRelationship() == com.schoolmanagement.people.guardian.Relationship.FATHER)
                .findFirst().ifPresent(g -> put(details, IdCardTemplate.Field.FATHER_NAME, g.getGuardian().fullName()));
        parents.stream().filter(g -> g.getRelationship() == com.schoolmanagement.people.guardian.Relationship.MOTHER)
                .findFirst().ifPresent(g -> put(details, IdCardTemplate.Field.MOTHER_NAME, g.getGuardian().fullName()));
        Optional<com.schoolmanagement.people.guardian.StudentGuardian> main = parents.stream()
                .filter(com.schoolmanagement.people.guardian.StudentGuardian::isPrimary).findFirst()
                .or(() -> parents.stream().findFirst());
        main.ifPresent(g -> put(details, IdCardTemplate.Field.PARENT_PHONE, blankToNull(g.getGuardian().getPhone())));
        parents.stream().filter(com.schoolmanagement.people.guardian.StudentGuardian::isEmergencyContact).findFirst()
                .or(() -> main)
                .ifPresent(g -> put(details, IdCardTemplate.Field.EMERGENCY_CONTACT, emergency(g)));
    }

    /** "Lakshmi Kumar (Mother) 98450 12345": who to call, and how. */
    private static String emergency(com.schoolmanagement.people.guardian.StudentGuardian g) {
        String relation = g.getRelationship() == null ? null : g.getRelationship().name().charAt(0)
                + g.getRelationship().name().substring(1).toLowerCase(java.util.Locale.ROOT);
        String phone = blankToNull(g.getGuardian().getPhone());
        String who = g.getGuardian().fullName() + (relation == null ? "" : " (" + relation + ")");
        return phone == null ? who : who + " " + phone;
    }

    private static void put(java.util.Map<IdCardTemplate.Field, String> details, IdCardTemplate.Field field, String value) {
        if (value != null && !value.isBlank()) {
            details.put(field, value.strip());
        }
    }

    /** The school as its cards need it, and the design they are drawn in (its own, or the default). */
    private record Loaded(IdCardPdf.School parts, IdCardDesignPolicy.Chosen chosen) {
    }

    private Loaded loaded() {
        Long schoolId = TenantContext.require();
        School school = schools.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
        return new Loaded(parts(school), designs.current(school));
    }

    private IdCardPdf.School parts(School school) {
        Long schoolId = school.getId();
        String address = String.join(", ", Stream.of(school.getAddress(), school.getCity())
                .filter(part -> part != null && !part.isBlank())
                .map(String::strip)
                .toList());
        byte[] logo = Optional.ofNullable(school.getLogoUrl())
                .flatMap(key -> files.read(schoolId, key))
                .orElse(null);
        // A signature uploaded for ID cards (2026-12-05) comes first; else the principal's from the school's profile.
        String cardSignature = school.getIdCardDesign() == null ? null : school.getIdCardDesign().cardSignature();
        byte[] signature = Optional.ofNullable(cardSignature != null ? cardSignature : school.getSignatureUrl())
                .flatMap(key -> files.read(schoolId, key))
                .orElse(null);
        Optional<AcademicSession> session = sessions.findByCurrentTrue();
        return new IdCardPdf.School(school.getName(), blankToNull(address), blankToNull(school.getPhone()), logo,
                signature, session.map(AcademicSession::getName).orElse(null),
                session.map(AcademicSession::getEndDate).orElse(null));
    }

    private static String name(Student student) {
        return (student.getFirstName() + " " + student.getLastName()).strip();
    }

    private static String name(Staff member) {
        return (member.getFirstName() + " " + member.getLastName()).strip();
    }

    private static String why(StaffStatus status) {
        return switch (status) {
            case RESIGNED -> "has resigned";
            case TERMINATED -> "no longer works here";
            case SUSPENDED -> "is suspended";
            case ACTIVE, ON_LEAVE -> "works here";
        };
    }

    private static String why(StudentStatus status) {
        return switch (status) {
            case INACTIVE -> "is not attending at present";
            case GRADUATED -> "has graduated";
            case TRANSFERRED -> "has moved to another school";
            case WITHDRAWN -> "has left the school";
            case ACTIVE -> "is studying here";
        };
    }

    /** Plain letters, digits and dashes: a file name every computer accepts. */
    // =====================================================================
    // Check before printing (owner, 2026-12-11, from sdev's "Check every row")

    /** One card that will not print as it should: whose it is, and what is wrong. */
    public record CardCheck(UUID id, String name, List<String> problems) {
    }

    /** The students of a section whose cards miss a photo or a detail on the design, or whose name must shrink. */
    @Transactional(readOnly = true)
    public List<CardCheck> checkSection(UUID sectionId, String look) {
        Section section = sections.findByUuid(sectionId)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Section", sectionId));
        AcademicSession session = sessions.findByCurrentTrue()
                .orElseThrow(() -> new BusinessRuleException("There is no current session, so no class has students yet."));
        Printing printing = printing(BuiltInDesigns.Kind.STUDENT, look);
        List<java.util.Map.Entry<UUID, IdCardPdf.Card>> cards = enrollments.findEnrolledInSection(section.getId(), session.getId())
                .stream()
                .filter(e -> !e.getStudent().isDeleted() && e.getStudent().getStatus() == StudentStatus.ACTIVE)
                .map(e -> java.util.Map.entry(e.getStudent().getUuid(), card(e.getStudent(), e)))
                .toList();
        return check(BuiltInDesigns.Kind.STUDENT, printing, cards);
    }

    /** The same for everyone working here. */
    @Transactional(readOnly = true)
    public List<CardCheck> checkAllStaff(String look) {
        Printing printing = printing(BuiltInDesigns.Kind.STAFF, look);
        List<java.util.Map.Entry<UUID, IdCardPdf.Card>> cards = working().stream()
                .map(s -> java.util.Map.entry(s.getUuid(), card(s))).toList();
        return check(BuiltInDesigns.Kind.STAFF, printing, cards);
    }

    /** Details that come from the school, not the person: never missing on one card only. */
    private static final java.util.Set<CardLayout.Field> SCHOOL_WIDE = java.util.EnumSet.of(CardLayout.Field.SCHOOL_NAME,
            CardLayout.Field.SCHOOL_ADDRESS, CardLayout.Field.SCHOOL_PHONE, CardLayout.Field.SESSION,
            CardLayout.Field.VALID_TILL, CardLayout.Field.ACADEMIC_YEAR, CardLayout.Field.NAME);

    private List<CardCheck> check(BuiltInDesigns.Kind kind, Printing printing,
                                  List<java.util.Map.Entry<UUID, IdCardPdf.Card>> cards) {
        IdCardPdf.School parts = partsFor(kind, ValidFor.SESSION);
        CardLayout layout = printing.layout();
        java.util.Set<CardLayout.Field> shown = java.util.EnumSet.noneOf(CardLayout.Field.class);
        CardLayout.Layer nameLayer = null;
        if (layout != null) {
            List<CardLayout.Layer> all = new java.util.ArrayList<>(layout.front());
            if (layout.back() != null) {
                all.addAll(layout.back());
            }
            for (CardLayout.Layer l : all) {
                if (l.field() != null && !l.hidden() && !SCHOOL_WIDE.contains(l.field())) {
                    shown.add(l.field());
                }
                if (l.type() == CardLayout.Type.FIELD && l.field() == CardLayout.Field.NAME && nameLayer == null) {
                    nameLayer = l;
                }
            }
        } else {
            List<String> fields = kind == BuiltInDesigns.Kind.STAFF ? printing.chosen().staffFields() : printing.chosen().fields();
            for (String f : fields) {
                try {
                    CardLayout.Field field = CardLayout.Field.valueOf(f);
                    if (!SCHOOL_WIDE.contains(field)) {
                        shown.add(field);
                    }
                } catch (IllegalArgumentException ignored) {
                    // A detail with no place on a drawn card.
                }
            }
        }
        // The name's place: the design's own, or Classic's (the card's width less its margins, at 10 points, bold).
        double nameWidthMm = nameLayer == null ? CardLayout.SHORT - 8 : nameLayer.w();
        float nameSize = nameLayer == null ? 10 : (float) nameLayer.size();
        List<CardCheck> out = new java.util.ArrayList<>();
        try (org.apache.pdfbox.pdmodel.PDDocument scratch = new org.apache.pdfbox.pdmodel.PDDocument()) {
            com.schoolmanagement.common.pdf.PdfText text = new com.schoolmanagement.common.pdf.PdfText(scratch);
            for (var entry : cards) {
                IdCardPdf.Card card = entry.getValue();
                Map<CardLayout.Field, String> values = IdCardLayoutPdf.values(parts, card);
                List<String> problems = new java.util.ArrayList<>();
                if (card.photo() == null) {
                    problems.add("No photo");
                }
                for (CardLayout.Field field : shown) {
                    if (!values.containsKey(field)) {
                        problems.add("No " + words(field));
                    }
                }
                if (text.width(card.name(), nameSize, true) > nameWidthMm * 72 / 25.4) {
                    problems.add("Long name: printed smaller to fit");
                }
                if (!problems.isEmpty()) {
                    out.add(new CardCheck(entry.getKey(), card.name(), problems));
                }
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out;
    }

    private static String words(CardLayout.Field field) {
        return field == CardLayout.Field.CLASS_SECTION ? "class and section"
                : field.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
    }

    /** The cards in an output other than A4 sheets: a PVC printer's PDF, or a zip of pictures or of one PDF a card. */
    private IdCardFile produce(BuiltInDesigns.Kind kind, Printing printing, List<IdCardPdf.Card> cards, ValidFor validFor,
                               Output output, String base) {
        IdCardPdf.School parts = partsFor(kind, validFor);
        boolean twoSided = twoSided(printing);
        if (output == Output.PVC) {
            return new IdCardFile(base + "-pvc.pdf", pvc(kind, printing, parts, cards), cards.size(), twoSided,
                    withoutPhoto(cards));
        }
        try (java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
             java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(bytes)) {
            java.util.Set<String> used = new java.util.HashSet<>();
            for (int i = 0; i < cards.size(); i++) {
                IdCardPdf.Card card = cards.get(i);
                String name = uniqueName(used, String.format("%03d-%s", i + 1, fileSafe(card.name())));
                byte[] one = pvc(kind, printing, parts, List.of(card));
                if (output == Output.PDF_EACH) {
                    entry(zip, name + ".pdf", one);
                    continue;
                }
                try (org.apache.pdfbox.pdmodel.PDDocument document = org.apache.pdfbox.Loader.loadPDF(one)) {
                    org.apache.pdfbox.rendering.PDFRenderer renderer = new org.apache.pdfbox.rendering.PDFRenderer(document);
                    for (int page = 0; page < document.getNumberOfPages(); page++) {
                        java.awt.image.BufferedImage image = renderer.renderImageWithDPI(page, 300,
                                org.apache.pdfbox.rendering.ImageType.RGB);
                        java.io.ByteArrayOutputStream picture = new java.io.ByteArrayOutputStream();
                        ImageIO.write(image, output == Output.JPG ? "jpg" : "png", picture);
                        String side = document.getNumberOfPages() > 1 ? (page == 0 ? "-front" : "-back") : "";
                        entry(zip, name + side + (output == Output.JPG ? ".jpg" : ".png"), picture.toByteArray());
                    }
                }
            }
            zip.finish();
            String what = output == Output.PDF_EACH ? "-pdf-each" : output == Output.JPG ? "-jpg" : "-png";
            return new IdCardFile(base + what + ".zip", bytes.toByteArray(), cards.size(), twoSided, withoutPhoto(cards));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The cards for a PVC printer, in the look that prints: one card to a card-sized page. */
    private byte[] pvc(BuiltInDesigns.Kind kind, Printing printing, IdCardPdf.School parts, List<IdCardPdf.Card> cards) {
        CardLayout layout = printing.layout();
        return layout == null
                ? IdCardPdf.pvc(designs.template(printing.chosen(), kind), parts, cards)
                : IdCardLayoutPdf.pvc(layout, parts, cards, kind == BuiltInDesigns.Kind.STAFF ? "Staff ID cards" : "Student ID cards");
    }

    private static void entry(java.util.zip.ZipOutputStream zip, String name, byte[] content) throws java.io.IOException {
        zip.putNextEntry(new java.util.zip.ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    private static String uniqueName(java.util.Set<String> used, String name) {
        String candidate = name;
        for (int n = 2; !used.add(candidate); n++) {
            candidate = name + "-" + n;
        }
        return candidate;
    }

    private static String fileSafe(String value) {
        return value.replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
