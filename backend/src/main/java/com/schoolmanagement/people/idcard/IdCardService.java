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
    public record IdCardFile(String fileName, byte[] pdf, int cards) {
    }

    /** A picture of the cards before they are downloaded or printed. */
    public record IdCardPreviewImage(byte[] png, int cards, int pages) {
    }

    /** One child's card, as a picture. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForStudent(UUID studentId) {
        IdCardFile file = forStudent(studentId);
        IdCardPreview.Picture picture = firstCard(BuiltInDesigns.Kind.STUDENT, file.pdf());
        return new IdCardPreviewImage(picture.png(), file.cards(), picture.pages());
    }

    /** One member of staff's card, as a picture. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForStaffMember(UUID staffId) {
        IdCardFile file = forStaffMember(staffId);
        IdCardPreview.Picture picture = firstCard(BuiltInDesigns.Kind.STAFF, file.pdf());
        return new IdCardPreviewImage(picture.png(), file.cards(), picture.pages());
    }

    /** The first page of all the staff's cards, as a picture. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForAllStaff() {
        IdCardFile file = forAllStaff();
        IdCardPreview.Picture picture = IdCardPreview.ofFirstPage(file.pdf());
        return new IdCardPreviewImage(picture.png(), file.cards(), picture.pages());
    }

    /** The first page of a section's cards, as a picture. */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewForSection(UUID sectionId) {
        IdCardFile file = forSection(sectionId);
        IdCardPreview.Picture picture = IdCardPreview.ofFirstPage(file.pdf());
        return new IdCardPreviewImage(picture.png(), file.cards(), picture.pages());
    }

    /** Whether the school's logo will print well on every card. */
    public enum LogoCheck {
        OK, MISSING, LOW_QUALITY
    }

    /** A logo whose shorter side is below this prints blurry at the card's size. */
    static final int LOGO_MIN_PIXELS = 200;

    /**
     * One card in a design that may not be saved yet, for the design page:
     * the chosen student's, or -- none chosen -- a student with a photo,
     * else any student at school, else a made-up one.
     */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewWith(IdCardTemplate design, UUID studentId) {
        Loaded school = loaded();
        IdCardPdf.Card card;
        if (studentId != null) {
            Student student = students.findByUuid(studentId)
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
            Enrollment now = enrollments.findCurrentForStudents(List.of(student.getId())).stream().findFirst().orElse(null);
            card = card(student, now);
        } else {
            card = sampleStudent();
        }
        IdCardPreview.Picture picture = IdCardPreview.ofCard(IdCardPdf.write(design, school.parts(), List.of(card)));
        return new IdCardPreviewImage(picture.png(), 1, picture.pages());
    }

    /**
     * One staff card in a design that may not be saved yet, for the design
     * page: the chosen member of staff's, or -- none chosen -- someone working
     * here with a photo, else anyone working here, else a made-up one.
     */
    @Transactional(readOnly = true)
    public IdCardPreviewImage previewStaffWith(IdCardTemplate design, UUID staffId) {
        Loaded school = loaded();
        IdCardPdf.Card card;
        if (staffId != null) {
            card = card(staffRepository.findByUuid(staffId)
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(() -> ResourceNotFoundException.of("Staff", staffId)));
        } else {
            card = sampleStaff();
        }
        IdCardPreview.Picture picture = IdCardPreview.ofCard(IdCardPdf.write(design, school.parts(), List.of(card)));
        return new IdCardPreviewImage(picture.png(), 1, picture.pages());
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

    private IdCardPdf.Card sampleStudent() {
        List<Enrollment> enrolled = sessions.findByCurrentTrue()
                .map(session -> enrollments.findEnrolledInSession(session.getId()))
                .orElse(List.of())
                .stream()
                .filter(e -> !e.getStudent().isDeleted() && e.getStudent().getStatus() == StudentStatus.ACTIVE)
                .toList();
        return enrolled.stream().filter(e -> e.getStudent().getPhotoUrl() != null).findFirst()
                .or(() -> enrolled.stream().findFirst())
                .map(e -> card(e.getStudent(), e))
                .orElse(new IdCardPdf.Card("Student Name", "Class – Section", "1", "B+", null));
    }

    private final StudentRepository students;
    private final SectionRepository sections;
    private final EnrollmentRepository enrollments;
    private final AcademicSessionRepository sessions;
    private final SchoolRepository schools;
    private final FileStorage files;
    private final IdCardDesignPolicy designs;
    private final StaffRepository staffRepository;
    private final StaffCardLinks cardLinks;
    private final CardDesignStore store;

    public IdCardService(StudentRepository students, SectionRepository sections, EnrollmentRepository enrollments,
                         AcademicSessionRepository sessions, SchoolRepository schools, FileStorage files,
                         IdCardDesignPolicy designs, StaffRepository staffRepository, StaffCardLinks cardLinks,
                         CardDesignStore store) {
        this.store = store;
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
        return new IdCardFile("id-card-" + fileSafe(student.getAdmissionNumber()) + ".pdf", pdf, 1);
    }

    @Transactional(readOnly = true)
    public IdCardFile forSection(UUID sectionId) {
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
        byte[] pdf = print(BuiltInDesigns.Kind.STUDENT, cards);
        log.info("{} ID cards for section {}", cards.size(), section.getId());
        return new IdCardFile("id-cards-" + fileSafe(group) + ".pdf", pdf, cards.size());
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
        return new IdCardFile("staff-id-card-" + fileSafe(member.getEmployeeNumber()) + ".pdf", pdf, 1);
    }

    /** Everyone working here, on leave included, by name. */
    @Transactional(readOnly = true)
    public IdCardFile forAllStaff() {
        List<IdCardPdf.Card> cards = working().stream().map(this::card).toList();
        if (cards.isEmpty()) {
            throw new BusinessRuleException("No staff are working here yet.");
        }
        byte[] pdf = print(BuiltInDesigns.Kind.STAFF, cards);
        log.info("{} staff ID cards", cards.size());
        return new IdCardFile("staff-id-cards.pdf", pdf, cards.size());
    }

    // =====================================================================
    // The designer (2026-11-30): the design that prints, and sample cards for its previews.

    /** The cards in the design that prints for this kind: Classic as before, or a designed layout. */
    private byte[] print(BuiltInDesigns.Kind kind, List<IdCardPdf.Card> cards) {
        Loaded school = loaded();
        CardDesignStore.Found design = store.printing(kind);
        return design.classic()
                ? IdCardPdf.write(school.design(), school.parts(), cards)
                : IdCardLayoutPdf.sheets(design.layout(), school.parts(), cards,
                        kind == BuiltInDesigns.Kind.STAFF ? "Staff ID cards" : "Student ID cards");
    }

    /** The first card of a printout, as a picture, wherever the printing design puts it. */
    private IdCardPreview.Picture firstCard(BuiltInDesigns.Kind kind, byte[] pdf) {
        CardDesignStore.Found design = store.printing(kind);
        if (design.classic()) {
            return IdCardPreview.ofCard(pdf);
        }
        float[] slot = IdCardLayoutPdf.firstSlot(design.layout());
        return IdCardPreview.ofArea(pdf, slot[0], slot[1], slot[2], slot[3]);
    }

    /** Classic, in the school's own colour, logo position and details. */
    @Transactional(readOnly = true)
    IdCardTemplate classicTemplate() {
        return loaded().design();
    }

    /** The school as a card needs it: name, address, logo, signature, session. */
    @Transactional(readOnly = true)
    IdCardPdf.School schoolParts() {
        return loaded().parts();
    }

    /** A real card to preview a design with -- someone with a photo if possible -- else a made-up one. */
    @Transactional(readOnly = true)
    IdCardPdf.Card sampleCard(BuiltInDesigns.Kind kind) {
        return kind == BuiltInDesigns.Kind.STAFF ? sampleStaff() : sampleStudent();
    }

    private IdCardPdf.Card sampleStaff() {
        List<Staff> working = working();
        return working.stream().filter(s -> s.getPhotoUrl() != null).findFirst()
                .or(() -> working.stream().findFirst())
                .map(this::card)
                .orElse(IdCardPdf.Card.staff("Staff Name", "Teacher", Map.of(
                        IdCardTemplate.Field.EMPLOYEE_ID, Optional.of("EMP-001"),
                        IdCardTemplate.Field.DEPARTMENT, Optional.of("Science"),
                        IdCardTemplate.Field.BLOOD_GROUP, Optional.of("O+"),
                        IdCardTemplate.Field.JOINING_DATE, Optional.of("01-06-2024")), null));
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
        return IdCardPdf.Card.staff(name(member), blankToNull(member.getDesignation()), details, photo,
                cardLinks.forCard(member));
    }

    private IdCardPdf.Card card(Student student, Enrollment now) {
        String placed = now == null ? null : now.getSchoolClass().getName() + " – " + now.getSection().getName();
        String roll = now == null ? null : blankToNull(now.getRollNumber());
        byte[] photo = Optional.ofNullable(student.getPhotoUrl())
                .flatMap(key -> files.read(TenantContext.require(), key))
                .orElse(null);
        return new IdCardPdf.Card(name(student), placed, roll, blankToNull(student.getBloodGroup()), photo);
    }

    /** The school as its cards need it, and the design they are drawn in (its own, or the default). */
    private record Loaded(IdCardPdf.School parts, IdCardTemplate design) {
    }

    private Loaded loaded() {
        Long schoolId = TenantContext.require();
        School school = schools.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
        return new Loaded(parts(school), designs.template(school));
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
        byte[] signature = Optional.ofNullable(school.getSignatureUrl())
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
    private static String fileSafe(String value) {
        return value.replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
