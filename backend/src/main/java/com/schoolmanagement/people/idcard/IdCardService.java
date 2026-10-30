package com.schoolmanagement.people.idcard;

import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Student ID cards as a PDF: one child, or everyone studying in a section.
 *
 * <p>Only a child who is studying here now gets a card. Everything is read
 * through the tenant-filtered repositories, so another school's student or
 * section is simply not found.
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
        IdCardPreview.Picture picture = IdCardPreview.ofCard(file.pdf());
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

    public IdCardService(StudentRepository students, SectionRepository sections, EnrollmentRepository enrollments,
                         AcademicSessionRepository sessions, SchoolRepository schools, FileStorage files,
                         IdCardDesignPolicy designs) {
        this.designs = designs;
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
        Loaded school = loaded();
        byte[] pdf = IdCardPdf.write(school.design(), school.parts(), List.of(card(student, now)));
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
        Loaded school = loaded();
        byte[] pdf = IdCardPdf.write(school.design(), school.parts(), cards);
        log.info("{} ID cards for section {}", cards.size(), section.getId());
        return new IdCardFile("id-cards-" + fileSafe(group) + ".pdf", pdf, cards.size());
    }

    // =====================================================================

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
