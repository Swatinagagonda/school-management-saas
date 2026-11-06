package com.schoolmanagement.academics;

import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.ClassSetupStatus;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.assignment.TeacherAssignmentService;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentRequest;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentResponse;
import com.schoolmanagement.people.enrollment.EnrollmentStatus;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.enrollment.dto.EnrollmentResponse;
import com.schoolmanagement.people.enrollment.dto.TransferRequest;
import com.schoolmanagement.people.enrollment.dto.UpdateEnrollmentStatusRequest;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.staff.dto.UpdateStaffStatusRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentSummary;
import com.schoolmanagement.people.student.StudentSpecifications;
import com.schoolmanagement.people.enrollment.ClassScope;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.people.student.dto.UpdateStudentStatusRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Classes, sections, subjects, enrolment and teacher assignments.
 *
 * <p>Not {@code @Transactional}: the tenant is resolved when a Hibernate
 * Session opens, so every scenario runs in its own transaction with the tenant
 * already set. A test-wide transaction would pin the whole class to whichever
 * tenant happened to be current first.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Academics")
class AcademicsServiceTest {

    @Autowired private AcademicStructureService structure;
    @Autowired private ClassSetupService classSetup;
    @Autowired private EnrollmentService enrollments;
    @Autowired private TeacherAssignmentService assignments;
    @Autowired private StudentService students;
    @Autowired private StaffService staff;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;

    @BeforeEach
    void createSchoolWithSession() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();

        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Acad " + u, "AC" + u, "ac" + u, premium)).getId();
        });

        // Everything in this module hangs off the current session, so it is
        // part of the fixture rather than something each test sets up.
        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    // =====================================================================
    // Fixtures
    // =====================================================================

    private ClassResponse grade(String name, int level) {
        return as(() -> structure.createClass(new ClassRequest(name, level, null)));
    }

    private SectionResponse section(ClassResponse in, String name, Integer capacity) {
        return as(() -> structure.createSection(in.id(), new SectionRequest(name, capacity, null)));
    }

    private SubjectResponse subject(String name, String code) {
        return as(() -> structure.createSubject(new SubjectRequest(name, code, SubjectType.CORE)));
    }

    private StudentDetail student(String first) {
        return as(() -> students.admit(new StudentRequest(
                first, "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER,
                LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));
    }

    private StaffDetail teacher(String first, StaffType type) {
        return as(() -> staff.hire(new StaffRequest(
                first, "Teacher", Gender.FEMALE, "+923001234567", "Teacher", type,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20),
                null, null, null, null, "Mathematics", "MSc", 8,
                new BigDecimal("75000.00"), null)));
    }

    private EnrollmentResponse enrol(StudentDetail who, SectionResponse where, String roll) {
        return as(() -> enrollments.enrol(new EnrollmentRequest(who.id(), where.id(), roll, null)));
    }

    // =====================================================================

    @Nested
    @DisplayName("Classes")
    class Classes {

        @Test
        @DisplayName("a new class starts with no sections and no students")
        void createsAClass() {
            ClassResponse created = grade("Grade 5", 5);

            assertThat(created.name()).isEqualTo("Grade 5");
            assertThat(created.numericLevel()).isEqualTo(5);
            assertThat(created.sections()).isEmpty();
            assertThat(created.totalStudents()).isZero();
        }

        @Test
        @DisplayName("two classes cannot share a name")
        void rejectsDuplicateNames() {
            grade("Grade 5", 5);

            assertThatThrownBy(() -> grade("Grade 5", 5))
                    .isInstanceOf(DuplicateResourceException.class)
                    .hasMessageContaining("Grade 5");
        }

        @Test
        @DisplayName("classes are listed by level, so Grade 2 comes before Grade 10")
        void ordersByLevelNotName() {
            grade("Grade 10", 10);
            grade("Grade 2", 2);

            // The reason numericLevel exists at all: sorting by name would put
            // "Grade 10" first.
            assertThat(as(() -> structure.listClasses()))
                    .extracting(ClassResponse::name)
                    .containsExactly("Grade 2", "Grade 10");
        }

        @Test
        @DisplayName("a class with enrolled students cannot be deleted")
        void refusesToDeleteAClassInUse() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            enrol(student("Ayesha"), a, null);

            assertThatThrownBy(() -> as(() -> {
                structure.deleteClass(five.id());
                return null;
            }))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("enrolled students");
        }

        @Test
        @DisplayName("deleting an empty class archives its sections too")
        void deletingAClassArchivesItsSections() {
            ClassResponse five = grade("Grade 5", 5);
            section(five, "A", 30);

            as(() -> {
                structure.deleteClass(five.id());
                return null;
            });

            assertThat(as(() -> structure.listClasses())).isEmpty();
            assertThat(as(() -> structure.listAllSections())).isEmpty();
        }
    }

    @Nested
    @DisplayName("Sections")
    class Sections {

        @Test
        @DisplayName("a section reports live occupancy against its capacity")
        void reportsOccupancy() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            enrol(student("Ayesha"), a, null);
            enrol(student("Bilal"), a, null);

            ClassResponse listed = as(() -> structure.listClasses()).getFirst();

            assertThat(listed.totalStudents()).isEqualTo(2);
            assertThat(listed.sections()).singleElement()
                    .satisfies(s -> {
                        assertThat(s.occupied()).isEqualTo(2);
                        assertThat(s.capacity()).isEqualTo(30);
                        assertThat(s.displayName()).isEqualTo("Grade 5 - A");
                    });
        }

        @Test
        @DisplayName("capacity cannot be cut below the students already seated")
        void refusesToShrinkBelowOccupancy() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            enrol(student("Ayesha"), a, null);
            enrol(student("Bilal"), a, null);

            assertThatThrownBy(() -> as(() ->
                    structure.updateSection(a.id(), new SectionRequest("A", 1, null))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already has 2 students");
        }

        @Test
        @DisplayName("only active teaching staff can be a class teacher")
        void rejectsNonTeachingClassTeacher() {
            ClassResponse five = grade("Grade 5", 5);
            StaffDetail accountant = teacher("Imran", StaffType.ADMIN);

            assertThatThrownBy(() -> as(() -> structure.createSection(
                    five.id(), new SectionRequest("A", 30, accountant.id()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not active teaching staff");
        }

        @Test
        @DisplayName("a teacher who has left cannot be a class teacher")
        void rejectsDepartedClassTeacher() {
            ClassResponse five = grade("Grade 5", 5);
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);

            as(() -> staff.changeStatus(sana.id(),
                    new UpdateStaffStatusRequest(StaffStatus.RESIGNED, null)));

            // Without this check a departed teacher would keep whatever access
            // a class teacher gets in Phase 9.
            assertThatThrownBy(() -> as(() -> structure.createSection(
                    five.id(), new SectionRequest("A", 30, sana.id()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not active teaching staff");
        }

        @Test
        @DisplayName("an active teacher is accepted and shown on the section")
        void acceptsActiveTeacher() {
            ClassResponse five = grade("Grade 5", 5);
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);

            SectionResponse created = as(() -> structure.createSection(
                    five.id(), new SectionRequest("A", 30, sana.id())));

            assertThat(created.classTeacherId()).isEqualTo(sana.id());
            assertThat(created.classTeacherName()).isEqualTo("Sana Teacher");
        }

        @Test
        @DisplayName("section names are unique within a class but not across classes")
        void sectionNamesAreScopedToTheClass() {
            ClassResponse five = grade("Grade 5", 5);
            ClassResponse six = grade("Grade 6", 6);
            section(five, "A", 30);

            assertThatThrownBy(() -> section(five, "A", 30))
                    .isInstanceOf(DuplicateResourceException.class);

            // Grade 6 - A is a different section entirely.
            assertThat(section(six, "A", 30).displayName()).isEqualTo("Grade 6 - A");
        }
    }

    @Nested
    @DisplayName("Subjects and curriculum")
    class Subjects {

        @Test
        @DisplayName("subject codes are normalised to uppercase")
        void normalisesCode() {
            assertThat(subject("Mathematics", "math").code()).isEqualTo("MATH");
        }

        @Test
        @DisplayName("a subject in a class curriculum cannot be deleted")
        void refusesToDeleteASubjectInUse() {
            ClassResponse five = grade("Grade 5", 5);
            SubjectResponse maths = subject("Mathematics", "MATH");

            as(() -> structure.addSubjectToClass(five.id(),
                    new ClassSubjectRequest(maths.id(), 100, 40, false)));

            assertThatThrownBy(() -> as(() -> {
                structure.deleteSubject(maths.id());
                return null;
            }))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("used by a class");
        }

        @Test
        @DisplayName("\"studied by N classes\" counts the current school year only, not next year's set-up too")
        void classCountIsThisYearOnly() {
            ClassResponse five = grade("Grade 5", 5);
            ClassResponse six = grade("Grade 6", 6);
            SubjectResponse maths = subject("Mathematics", "MATH");
            as(() -> structure.addSubjectToClass(five.id(), new ClassSubjectRequest(maths.id(), 100, 40, false)));
            as(() -> structure.addSubjectToClass(six.id(), new ClassSubjectRequest(maths.id(), 100, 40, false)));

            // Next year made current for a moment, Grade 5 given Maths there, then this year current again.
            AcademicSession thisYear = as(() -> sessionRepository.findByCurrentTrue().orElseThrow());
            AcademicSession nextYear = as(() -> {
                AcademicSession current = sessionRepository.findById(thisYear.getId()).orElseThrow();
                current.setCurrent(false);
                sessionRepository.saveAndFlush(current);
                return sessionRepository.saveAndFlush(new AcademicSession(
                        "2027-2028", LocalDate.of(2027, 4, 1), LocalDate.of(2028, 3, 31), true));
            });
            as(() -> structure.addSubjectToClass(five.id(), new ClassSubjectRequest(maths.id(), 100, 40, false)));
            as(() -> {
                AcademicSession next = sessionRepository.findById(nextYear.getId()).orElseThrow();
                next.setCurrent(false);
                sessionRepository.saveAndFlush(next);
                AcademicSession current = sessionRepository.findById(thisYear.getId()).orElseThrow();
                current.setCurrent(true);
                return sessionRepository.saveAndFlush(current);
            });

            assertThat(as(() -> structure.listSubjects()))
                    .filteredOn(s -> s.code().equals("MATH")).singleElement()
                    .extracting(SubjectResponse::classCount).isEqualTo(2L);
        }

        @Test
        @DisplayName("passing marks cannot exceed maximum marks")
        void rejectsImpossibleMarkScheme() {
            ClassResponse five = grade("Grade 5", 5);
            SubjectResponse maths = subject("Mathematics", "MATH");

            assertThatThrownBy(() -> as(() -> structure.addSubjectToClass(
                    five.id(), new ClassSubjectRequest(maths.id(), 50, 60, false))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Passing marks");
        }

        @Test
        @DisplayName("a subject cannot be added to the same class twice")
        void rejectsDuplicateCurriculumEntry() {
            ClassResponse five = grade("Grade 5", 5);
            SubjectResponse maths = subject("Mathematics", "MATH");
            var request = new ClassSubjectRequest(maths.id(), 100, 40, false);

            as(() -> structure.addSubjectToClass(five.id(), request));

            assertThatThrownBy(() -> as(() -> structure.addSubjectToClass(five.id(), request)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already one of");
        }

        @Test
        @DisplayName("the curriculum lists the teacher of each subject")
        void curriculumShowsTheTeacher() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            SubjectResponse maths = subject("Mathematics", "MATH");
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);

            as(() -> structure.addSubjectToClass(five.id(),
                    new ClassSubjectRequest(maths.id(), 100, 40, false)));
            as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana.id(), a.id(), maths.id())));

            assertThat(as(() -> structure.listCurriculum(five.id()))).singleElement()
                    .satisfies(entry -> {
                        assertThat(entry.subjectCode()).isEqualTo("MATH");
                        assertThat(entry.teacherName()).isEqualTo("Sana Teacher");
                        assertThat(entry.maxMarks()).isEqualTo(100);
                    });
        }
    }

    @Nested
    @DisplayName("Enrolment")
    class Enrolment {

        @Test
        @DisplayName("enrolling places a student in a section for the current session")
        void enrols() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);

            EnrollmentResponse enrolment = enrol(student("Ayesha"), a, "12");

            assertThat(enrolment.className()).isEqualTo("Grade 5");
            assertThat(enrolment.sectionName()).isEqualTo("Grade 5 - A");
            assertThat(enrolment.sessionName()).isEqualTo("2026-2027");
            assertThat(enrolment.rollNumber()).isEqualTo("12");
            assertThat(enrolment.status()).isEqualTo(EnrollmentStatus.ENROLLED);
        }

        @Test
        @DisplayName("a student cannot be enrolled twice in one session")
        void rejectsDoubleEnrolment() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            SectionResponse b = section(five, "B", 30);
            StudentDetail ayesha = student("Ayesha");

            enrol(ayesha, a, null);

            // This is the constraint that makes "which class is this child in?"
            // have exactly one answer.
            assertThatThrownBy(() -> enrol(ayesha, b, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already enrolled");
        }

        @Test
        @DisplayName("a full section refuses another student")
        void enforcesCapacity() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse tiny = section(five, "A", 1);
            enrol(student("Ayesha"), tiny, null);

            assertThatThrownBy(() -> enrol(student("Bilal"), tiny, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("is full");
        }

        @Test
        @DisplayName("a section with no capacity set accepts everyone")
        void unlimitedCapacityAcceptsEveryone() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse open = section(five, "A", null);

            enrol(student("Ayesha"), open, null);
            enrol(student("Bilal"), open, null);

            assertThat(as(() -> enrollments.roster(open.id()))).hasSize(2);
        }

        @Test
        @DisplayName("an inactive student cannot be enrolled")
        void rejectsInactiveStudent() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            StudentDetail ayesha = student("Ayesha");

            as(() -> students.changeStatus(ayesha.id(),
                    new UpdateStudentStatusRequest(StudentStatus.WITHDRAWN, null)));

            assertThatThrownBy(() -> enrol(ayesha, a, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("cannot be enrolled");
        }

        @Test
        @DisplayName("roll numbers are unique within a section")
        void rejectsDuplicateRollNumber() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            enrol(student("Ayesha"), a, "12");

            assertThatThrownBy(() -> enrol(student("Bilal"), a, "12"))
                    .isInstanceOf(DuplicateResourceException.class)
                    .hasMessageContaining("Roll number");
        }

        @Test
        @DisplayName("the same roll number is fine in a different section")
        void rollNumbersAreScopedToTheSection() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            SectionResponse b = section(five, "B", 30);

            enrol(student("Ayesha"), a, "1");

            assertThat(enrol(student("Bilal"), b, "1").rollNumber()).isEqualTo("1");
        }

        @Test
        @DisplayName("an enrolment cannot be back-dated into the future")
        void rejectsFutureDate() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            StudentDetail ayesha = student("Ayesha");

            assertThatThrownBy(() -> as(() -> enrollments.enrol(new EnrollmentRequest(
                    ayesha.id(), a.id(), null, LocalDate.now().plusDays(1)))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("future");
        }

        @Test
        @DisplayName("transfer moves the same enrolment, keeping one row per session")
        void transfers() {
            ClassResponse five = grade("Grade 5", 5);
            ClassResponse six = grade("Grade 6", 6);
            SectionResponse fiveA = section(five, "A", 30);
            SectionResponse sixA = section(six, "A", 30);
            StudentDetail ayesha = student("Ayesha");

            EnrollmentResponse before = enrol(ayesha, fiveA, "12");
            EnrollmentResponse after = as(() ->
                    enrollments.transfer(before.id(), new TransferRequest(sixA.id(), "3")));

            // Same enrolment id: attendance and invoices already pointing at it
            // stay attached to the student.
            assertThat(after.id()).isEqualTo(before.id());
            assertThat(after.sectionName()).isEqualTo("Grade 6 - A");
            // The denormalised class column moved with the section.
            assertThat(after.className()).isEqualTo("Grade 6");
            assertThat(after.rollNumber()).isEqualTo("3");

            assertThat(as(() -> enrollments.historyFor(ayesha.id()))).hasSize(1);
            assertThat(as(() -> enrollments.roster(fiveA.id()))).isEmpty();
            assertThat(as(() -> enrollments.roster(sixA.id()))).hasSize(1);
        }

        @Test
        @DisplayName("transfer without a new roll number clears the old one")
        void transferClearsTheOldRollNumber() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            SectionResponse b = section(five, "B", 30);
            StudentDetail ayesha = student("Ayesha");

            EnrollmentResponse before = enrol(ayesha, a, "12");
            EnrollmentResponse after = as(() ->
                    enrollments.transfer(before.id(), new TransferRequest(b.id(), null)));

            // Roll 12 may already belong to someone in section B, so it is
            // never carried across silently.
            assertThat(after.rollNumber()).isNull();
        }

        @Test
        @DisplayName("transfer into a full section is refused")
        void transferRespectsCapacity() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            SectionResponse tiny = section(five, "B", 1);

            enrol(student("Bilal"), tiny, null);
            EnrollmentResponse ayesha = enrol(student("Ayesha"), a, null);

            assertThatThrownBy(() -> as(() ->
                    enrollments.transfer(ayesha.id(), new TransferRequest(tiny.id(), null))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("is full");
        }

        @Test
        @DisplayName("transferring to the same section is rejected")
        void rejectsPointlessTransfer() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 30);
            EnrollmentResponse enrolment = enrol(student("Ayesha"), a, null);

            assertThatThrownBy(() -> as(() ->
                    enrollments.transfer(enrolment.id(), new TransferRequest(a.id(), null))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already in");
        }

        @Test
        @DisplayName("withdrawing frees the seat but keeps the record")
        void withdrawalFreesTheSeat() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse tiny = section(five, "A", 1);
            StudentDetail ayesha = student("Ayesha");
            EnrollmentResponse enrolment = enrol(ayesha, tiny, null);

            as(() -> enrollments.changeStatus(enrolment.id(),
                    new UpdateEnrollmentStatusRequest(EnrollmentStatus.WITHDRAWN)));

            // The seat is free again...
            assertThat(enrol(student("Bilal"), tiny, null).status())
                    .isEqualTo(EnrollmentStatus.ENROLLED);
            // ...but the history is intact, which a leaver's certificate needs.
            assertThat(as(() -> enrollments.historyFor(ayesha.id()))).singleElement()
                    .extracting(EnrollmentResponse::status)
                    .isEqualTo(EnrollmentStatus.WITHDRAWN);
            // And a withdrawn student is off the register.
            assertThat(as(() -> enrollments.roster(tiny.id())))
                    .extracting(EnrollmentResponse::studentName)
                    .containsExactly("Bilal Pupil");
        }

        @Test
        @DisplayName("a student with no enrolment this session is reported as not found")
        void reportsMissingEnrolment() {
            StudentDetail ayesha = student("Ayesha");

            assertThatThrownBy(() -> as(() -> enrollments.currentFor(ayesha.id())))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("not enrolled");
        }
    }

    @Nested
    @DisplayName("Teacher assignments")
    class Assignments {

        private ClassResponse five;
        private SectionResponse sectionA;
        private SubjectResponse maths;

        @BeforeEach
        void curriculum() {
            five = grade("Grade 5", 5);
            sectionA = section(five, "A", 30);
            maths = subject("Mathematics", "MATH");
            as(() -> structure.addSubjectToClass(five.id(),
                    new ClassSubjectRequest(maths.id(), 100, 40, false)));
        }

        @Test
        @DisplayName("assigning a teacher grants them access to that section")
        void assigns() {
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);

            TeacherAssignmentResponse assignment = as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana.id(), sectionA.id(), maths.id())));

            assertThat(assignment.teacherName()).isEqualTo("Sana Teacher");
            assertThat(assignment.subjectCode()).isEqualTo("MATH");
            assertThat(assignment.sectionName()).isEqualTo("Grade 5 - A");

            assertThat(as(() -> assignments.forTeacher(sana.id()))).hasSize(1);
            assertThat(as(() -> assignments.forSection(sectionA.id()))).hasSize(1);
        }

        @Test
        @DisplayName("non-teaching staff cannot be assigned a subject")
        void rejectsNonTeachingStaff() {
            StaffDetail accountant = teacher("Imran", StaffType.ADMIN);

            // This row is an authorisation input: it would let the accountant
            // mark a register in Phase 9.
            assertThatThrownBy(() -> as(() -> assignments.assign(
                    new TeacherAssignmentRequest(accountant.id(), sectionA.id(), maths.id()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not active teaching staff");
        }

        @Test
        @DisplayName("a departed teacher cannot be assigned a subject")
        void rejectsDepartedTeacher() {
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);
            as(() -> staff.changeStatus(sana.id(),
                    new UpdateStaffStatusRequest(StaffStatus.RESIGNED, null)));

            assertThatThrownBy(() -> as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana.id(), sectionA.id(), maths.id()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not active teaching staff");
        }

        @Test
        @DisplayName("a subject outside the class curriculum cannot be assigned")
        void rejectsSubjectNotInCurriculum() {
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);
            SubjectResponse physics = subject("Physics", "PHY");

            // Grade 5 does not study Physics, so access to that register would
            // have no legitimate use.
            assertThatThrownBy(() -> as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana.id(), sectionA.id(), physics.id()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not one of");
        }

        @Test
        @DisplayName("two teachers cannot own the same subject in one section")
        void rejectsDuplicateSubjectSlot() {
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);
            StaffDetail hina = teacher("Hina", StaffType.TEACHING);

            as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana.id(), sectionA.id(), maths.id())));

            assertThatThrownBy(() -> as(() -> assignments.assign(
                    new TeacherAssignmentRequest(hina.id(), sectionA.id(), maths.id()))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already teaches");
        }

        @Test
        @DisplayName("the same teacher may take one subject in several sections")
        void allowsOneTeacherAcrossSections() {
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);
            SectionResponse sectionB = section(five, "B", 30);

            as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana.id(), sectionA.id(), maths.id())));
            as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana.id(), sectionB.id(), maths.id())));

            assertThat(as(() -> assignments.forTeacher(sana.id()))).hasSize(2);
        }

        @Test
        @DisplayName("access follows the assignment: granted on assign, gone on unassign")
        void accessFollowsTheAssignment() {
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);

            TeacherAssignmentResponse assignment = as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana.id(), sectionA.id(), maths.id())));

            assertThat(as(() -> assignments.forSection(sectionA.id()))).hasSize(1);

            as(() -> {
                assignments.unassign(assignment.id());
                return null;
            });

            // This is what Phase 9 will consult before letting anyone mark a
            // register, so revocation has to be immediate.
            assertThat(as(() -> assignments.forSection(sectionA.id()))).isEmpty();
        }
    }

    @Nested
    @DisplayName("The class set-up guide's counts")
    class ClassSetup {

        @Test
        @DisplayName("counts what is missing this school year, and names where each Next step goes")
        void countsWhatIsMissing() {
            ClassResponse five = grade("Grade 5", 5);
            grade("Grade 6", 6);
            SectionResponse a = section(five, "A", 40);
            section(five, "B", 40);
            SubjectResponse maths = subject("Mathematics", "MATH");
            as(() -> structure.addSubjectToClass(five.id(), new ClassSubjectRequest(maths.id(), 100, 40, false)));
            // Maths is taught in 5 A only; 5 B has no maths teacher.
            StaffDetail sana = teacher("Sana", StaffType.TEACHING);
            as(() -> assignments.assign(new TeacherAssignmentRequest(sana.id(), a.id(), maths.id())));
            enrol(student("Placed"), a, "1");
            student("Waiting");

            ClassSetupStatus status = as(() -> classSetup.status());

            assertThat(status.classes()).isEqualTo(2);
            assertThat(status.classesWithoutSections()).isEqualTo(1);
            assertThat(status.sectionsWithoutClassTeacher()).isEqualTo(2);
            assertThat(status.firstClassMissingSections()).isEqualTo(five.id());
            assertThat(status.classesWithoutSubjects()).isEqualTo(1);
            assertThat(status.classesWithSubjectsUntaught()).isEqualTo(1);
            assertThat(status.firstClassMissingTeachers()).isEqualTo(five.id());
            assertThat(status.studentsNotInAClass()).isEqualTo(1);
            assertThat(status.firstSection()).isEqualTo(a.id());
        }
    }

    @Nested
    @DisplayName("A student leaving the school")
    class Leaving {

        @Test
        @DisplayName("Transferred: the day and reason are kept, the class place ends; back to Active clears them")
        void transferredLeavesTheClass() {
            ClassResponse five = grade("Grade 5", 5);
            SectionResponse a = section(five, "A", 40);
            StudentDetail ravi = student("Ravi");
            enrol(ravi, a, "1");

            StudentDetail left = as(() -> students.changeStatus(ravi.id(), new UpdateStudentStatusRequest(
                    StudentStatus.TRANSFERRED, "Family moved to Pune", LocalDate.of(2026, 10, 31))));

            assertThat(left.leftOn()).isEqualTo(LocalDate.of(2026, 10, 31));
            assertThat(left.leavingReason()).isEqualTo("Family moved to Pune");
            assertThat(as(() -> enrollments.roster(a.id()))).isEmpty();
            // Still a student record: found among former students, never deleted.
            assertThat(as(() -> students.searchIn(null, null, null, ClassScope.ALL, PageRequest.of(0, 20), null, false,
                    StudentSpecifications.formerStudents(LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31)))).content())
                    .extracting(StudentSummary::firstName).containsExactly("Ravi");

            StudentDetail back = as(() -> students.changeStatus(ravi.id(), new UpdateStudentStatusRequest(StudentStatus.ACTIVE, null)));
            assertThat(back.leftOn()).isNull();
            assertThat(back.leavingReason()).isNull();
        }

        @Test
        @DisplayName("Passed out keeps this year's class place, so their final results stay with the class")
        void passedOutKeepsThisYear() {
            ClassResponse ten = grade("Grade 10", 10);
            SectionResponse a = section(ten, "A", 40);
            StudentDetail meera = student("Meera");
            enrol(meera, a, "1");

            StudentDetail left = as(() -> students.changeStatus(meera.id(), new UpdateStudentStatusRequest(StudentStatus.GRADUATED, null)));

            assertThat(left.leftOn()).isNotNull();
            assertThat(as(() -> enrollments.roster(a.id()))).extracting(EnrollmentResponse::studentName).containsExactly("Meera Pupil");
        }
    }
}
