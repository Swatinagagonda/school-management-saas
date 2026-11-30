package com.schoolmanagement.exams;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.dto.ClassResultResponse;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.ExamStatusRequest;
import com.schoolmanagement.exams.dto.GradeBandRequest;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.MarksSheetResponse;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.exams.dto.SaveMarksResponse;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.assignment.TeacherAssignmentService;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentRequest;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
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
 * Exams, marks entry and results.
 *
 * <p>Not {@code @Transactional}: the tenant is resolved when a Hibernate
 * Session opens, so each scenario runs in its own transaction with the tenant
 * already set.
 *
 * <p>Scenarios run as a real persisted SCHOOL_ADMIN unless a case deliberately
 * swaps in a teacher, so permissions come from the V3 seed rather than a
 * fabricated set.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Exams")
class ExamServiceTest {

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;
    @Autowired private PapersToMarkService papersToMark;
    @Autowired private ResultService results;
    @Autowired private GradingService grading;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private StaffService staffService;
    @Autowired private TeacherAssignmentService assignments;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private ClassResponse grade;
    private SectionResponse section;
    private SubjectResponse maths;
    private SubjectResponse science;

    private static final LocalDate EXAM_START = LocalDate.of(2026, 9, 1);
    private static final LocalDate EXAM_END = LocalDate.of(2026, 9, 10);

    @BeforeEach
    void setUpSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();

        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Exam " + u, "EX" + u, "ex" + u, premium)).getId();
        });

        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));

        signInAs("SCHOOL_ADMIN", "admin");

        grade = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        section = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));

        maths = as(() -> academics.createSubject(
                new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
        science = as(() -> academics.createSubject(
                new SubjectRequest("Science", "SCI", SubjectType.CORE)));

        as(() -> academics.addSubjectToClass(grade.id(),
                new ClassSubjectRequest(maths.id(), 100, 40, false)));
        as(() -> academics.addSubjectToClass(grade.id(),
                new ClassSubjectRequest(science.id(), 100, 40, false)));

        // A conventional scale, so grade resolution is exercised realistically.
        band("A", "80.00", "100.00", true);
        band("B", "60.00", "79.99", true);
        band("C", "40.00", "59.99", true);
        band("F", "0.00", "39.99", false);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    /** Signs in as a real persisted user, so permissions come from the V3 seed. */
    private Long signInAs(String roleCode, String local) {
        Long userId = as(() -> {
            Role role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId,
                    local + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Test", roleCode);
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
        signInAsExisting(userId);
        return userId;
    }

    private void signInAsExisting(Long userId) {
        User loaded = as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow());
        UserPrincipal principal = UserPrincipal.from(loaded);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
    }

    // ---------------------------------------------------------------- fixtures

    private void band(String grade, String min, String max, boolean passing) {
        as(() -> grading.create(new GradeBandRequest(
                grade, new BigDecimal(min), new BigDecimal(max), null, null, passing)));
    }

    private ExamResponse exam(String name) {
        return as(() -> exams.create(new ExamRequest(
                name, ExamType.MIDTERM, new BigDecimal("100.00"), EXAM_START, EXAM_END)));
    }

    private ExamScheduleResponse paper(ExamResponse exam, SubjectResponse subject, String max) {
        return as(() -> exams.addSchedule(exam.id(), new ExamScheduleRequest(
                grade.id(), subject.id(), EXAM_START, null, null,
                new BigDecimal(max), new BigDecimal("40.00"), null)));
    }

    private StudentDetail enrolledStudent(String first) {
        StudentDetail admitted = as(() -> students.admit(new StudentRequest(
                first, "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER,
                LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));

        as(() -> enrollments.enrol(new EnrollmentRequest(admitted.id(), section.id(), null, null)));
        return admitted;
    }

    private SaveMarksResponse saveMarks(ExamScheduleResponse paper, MarkEntry... entries) {
        return as(() -> marks.save(
                new SaveMarksRequest(paper.id(), List.of(entries)), section.id()));
    }

    private static MarkEntry mark(StudentDetail who, String score) {
        return new MarkEntry(who.id(), new BigDecimal(score), false, null);
    }

    private static MarkEntry absent(StudentDetail who) {
        return new MarkEntry(who.id(), null, true, "Sick");
    }

    // =====================================================================

    @Nested
    @DisplayName("Exams and papers")
    class ExamsAndPapers {

        @Test
        @DisplayName("an exam starts as a draft with no papers")
        void createsExam() {
            ExamResponse created = exam("Mid-Term");

            assertThat(created.name()).isEqualTo("Mid-Term");
            assertThat(created.status()).isEqualTo(ExamStatus.DRAFT);
            assertThat(created.published()).isFalse();
            assertThat(created.paperCount()).isZero();
        }

        @Test
        @DisplayName("two exams cannot share a name in one session")
        void rejectsDuplicateName() {
            exam("Mid-Term");

            assertThatThrownBy(() -> exam("Mid-Term"))
                    .isInstanceOf(DuplicateResourceException.class);
        }

        @Test
        @DisplayName("an end date before the start date is rejected")
        void rejectsInvertedDates() {
            assertThatThrownBy(() -> as(() -> exams.create(new ExamRequest(
                    "Backwards", ExamType.TEST, null, EXAM_END, EXAM_START))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("end date");
        }

        @Test
        @DisplayName("a paper cannot be scheduled for a subject outside the curriculum")
        void rejectsSubjectOutsideCurriculum() {
            ExamResponse midTerm = exam("Mid-Term");
            SubjectResponse art = as(() -> academics.createSubject(
                    new SubjectRequest("Art", "ART", SubjectType.ACTIVITY)));

            assertThatThrownBy(() -> paper(midTerm, art, "100.00"))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not one of");
        }

        @Test
        @DisplayName("the same subject cannot be scheduled twice for one class")
        void rejectsDuplicatePaper() {
            ExamResponse midTerm = exam("Mid-Term");
            paper(midTerm, maths, "100.00");

            // Two papers would double-count the subject in every total.
            assertThatThrownBy(() -> paper(midTerm, maths, "50.00"))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("already has");
        }

        @Test
        @DisplayName("passing marks above maximum marks are rejected")
        void rejectsImpossiblePassMark() {
            ExamResponse midTerm = exam("Mid-Term");

            assertThatThrownBy(() -> as(() -> exams.addSchedule(midTerm.id(),
                    new ExamScheduleRequest(grade.id(), maths.id(), EXAM_START, null, null,
                            new BigDecimal("50.00"), new BigDecimal("60.00"), null))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Passing marks");
        }

        @Test
        @DisplayName("a paper with marks against it cannot be removed")
        void refusesDeletingPaperWithMarks() {
            ExamResponse midTerm = exam("Mid-Term");
            ExamScheduleResponse mathsPaper = paper(midTerm, maths, "100.00");
            StudentDetail ayesha = enrolledStudent("Ayesha");
            saveMarks(mathsPaper, mark(ayesha, "75.00"));

            assertThatThrownBy(() -> as(() -> {
                exams.deleteSchedule(mathsPaper.id());
                return null;
            }))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("Marks have been entered");
        }
    }

    @Nested
    @DisplayName("Marks entry (EXM-3, EXM-4)")
    class MarksEntry {

        private ExamResponse midTerm;
        private ExamScheduleResponse mathsPaper;

        @BeforeEach
        void scheduleAPaper() {
            midTerm = exam("Mid-Term");
            mathsPaper = paper(midTerm, maths, "100.00");
        }

        @Test
        @DisplayName("an unmarked grid has null marks, not zeros")
        void unmarkedIsNull() {
            enrolledStudent("Ayesha");

            MarksSheetResponse sheet = as(() -> marks.marksSheet(mathsPaper.id(), section.id()));

            // A zero would be indistinguishable from a real score of nothing.
            assertThat(sheet.students()).singleElement().satisfies(row -> {
                assertThat(row.marksObtained()).isNull();
                assertThat(row.absent()).isFalse();
            });
            assertThat(sheet.editable()).isTrue();
        }

        @Test
        @DisplayName("saving records marks and tallies pass and fail")
        void savesMarks() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            StudentDetail bilal = enrolledStudent("Bilal");

            SaveMarksResponse result = saveMarks(mathsPaper,
                    mark(ayesha, "85.00"), mark(bilal, "30.00"));

            assertThat(result.created()).isEqualTo(2);
            assertThat(result.updated()).isZero();
            assertThat(result.passed()).isEqualTo(1);
            assertThat(result.failed()).isEqualTo(1);
            assertThat(result.highest()).isEqualTo("85.00");
            assertThat(result.average()).isEqualTo("57.50");
        }

        @Test
        @DisplayName("re-saving updates in place and never duplicates")
        void savingIsIdempotent() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            SaveMarksResponse first = saveMarks(mathsPaper, mark(ayesha, "70.00"));
            SaveMarksResponse second = saveMarks(mathsPaper, mark(ayesha, "80.00"));

            assertThat(first.created()).isEqualTo(1);
            assertThat(second.created()).isZero();
            assertThat(second.updated()).isEqualTo(1);

            assertThat(as(() -> marks.marksSheet(mathsPaper.id(), section.id())).students())
                    .singleElement()
                    .satisfies(row -> assertThat(row.marksObtained()).isEqualTo("80.00"));
        }

        @Test
        @DisplayName("marks above the paper maximum are rejected")
        void rejectsMarksAboveMaximum() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            // No CHECK constraint can reach max_marks on the parent paper, so
            // this is the only place the upper bound is enforced.
            assertThatThrownBy(() -> saveMarks(mathsPaper, mark(ayesha, "101.00")))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("outside 0-100.00");
        }

        @Test
        @DisplayName("a mark exactly at the maximum is accepted")
        void acceptsFullMarks() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            assertThat(saveMarks(mathsPaper, mark(ayesha, "100.00")).created()).isEqualTo(1);
        }

        @Test
        @DisplayName("EXM-4: absent is stored distinctly from zero")
        void absentIsNotZero() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            StudentDetail bilal = enrolledStudent("Bilal");

            saveMarks(mathsPaper, absent(ayesha), mark(bilal, "0.00"));

            MarksSheetResponse sheet = as(() -> marks.marksSheet(mathsPaper.id(), section.id()));

            assertThat(sheet.students())
                    .filteredOn(row -> row.studentName().startsWith("Ayesha"))
                    .singleElement()
                    .satisfies(row -> {
                        assertThat(row.absent()).isTrue();
                        assertThat(row.marksObtained()).isNull();
                    });

            assertThat(sheet.students())
                    .filteredOn(row -> row.studentName().startsWith("Bilal"))
                    .singleElement()
                    .satisfies(row -> {
                        assertThat(row.absent()).isFalse();
                        assertThat(row.marksObtained()).isEqualTo("0.00");
                    });
        }

        @Test
        @DisplayName("a paper counts as missing only students with neither a mark nor an absent entry")
        void studentsMissingLeavesOutAbsent() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            StudentDetail bilal = enrolledStudent("Bilal");
            enrolledStudent("Chen");

            assertThat(as(() -> exams.schedules(midTerm.id())).getFirst().studentsMissing()).isEqualTo(3);

            saveMarks(mathsPaper, absent(ayesha), mark(bilal, "0.00"));

            assertThat(as(() -> exams.schedules(midTerm.id())).getFirst().studentsMissing()).isEqualTo(1);
        }

        @Test
        @DisplayName("a row carrying both absent and a mark is rejected")
        void rejectsAbsentWithMarks() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            assertThatThrownBy(() -> saveMarks(mathsPaper,
                    new MarkEntry(ayesha.id(), new BigDecimal("50.00"), true, null)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("cannot also have marks");
        }

        @Test
        @DisplayName("a blank row that is neither a mark nor an absence is rejected")
        void rejectsBlankRow() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            assertThatThrownBy(() -> saveMarks(mathsPaper,
                    new MarkEntry(ayesha.id(), null, false, null)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("neither");
        }

        @Test
        @DisplayName("the same student twice in one grid is rejected")
        void rejectsDuplicateStudent() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            assertThatThrownBy(() -> saveMarks(mathsPaper,
                    mark(ayesha, "50.00"), mark(ayesha, "60.00")))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("twice");
        }

        @Test
        @DisplayName("a student from another section cannot be marked")
        void rejectsForeignStudent() {
            StudentDetail enrolled = enrolledStudent("Ayesha");
            StudentDetail outsider = as(() -> students.admit(new StudentRequest(
                    "Outsider", "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER,
                    LocalDate.of(2024, 4, 1), null, null, null, null, null,
                    null, null, null, null, List.of(), null, null)));

            assertThatThrownBy(() -> saveMarks(mathsPaper,
                    mark(enrolled, "50.00"), mark(outsider, "60.00")))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not enrolled");
        }

        @Test
        @DisplayName("a paper set for another class cannot be marked against this section")
        void rejectsMismatchedSection() {
            ClassResponse grade6 = as(() -> academics.createClass(new ClassRequest("Grade 6", 6, null)));
            SectionResponse sixA = as(() -> academics.createSection(
                    grade6.id(), new SectionRequest("A", 40, null)));
            enrolledStudent("Ayesha");

            assertThatThrownBy(() -> as(() -> marks.marksSheet(mathsPaper.id(), sixA.id())))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("not set for");
        }
    }

    @Nested
    @DisplayName("Publication (EXM-8)")
    class Publication {

        @Test
        @DisplayName("an exam with no papers cannot be published")
        void refusesPublishingWithoutPapers() {
            ExamResponse midTerm = exam("Mid-Term");

            assertThatThrownBy(() -> as(() -> exams.publish(midTerm.id())))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("no papers");
        }

        @Test
        @DisplayName("an exam with no marks cannot be published")
        void refusesPublishingWithoutMarks() {
            ExamResponse midTerm = exam("Mid-Term");
            paper(midTerm, maths, "100.00");

            // Publishing now would tell every parent their child has no result.
            assertThatThrownBy(() -> as(() -> exams.publish(midTerm.id())))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("No marks have been entered");
        }

        @Test
        @DisplayName("publishing makes marks read-only")
        void publishingLocksMarks() {
            ExamResponse midTerm = exam("Mid-Term");
            ExamScheduleResponse mathsPaper = paper(midTerm, maths, "100.00");
            StudentDetail ayesha = enrolledStudent("Ayesha");
            saveMarks(mathsPaper, mark(ayesha, "75.00"));

            ExamResponse published = as(() -> exams.publish(midTerm.id()));
            assertThat(published.published()).isTrue();
            assertThat(published.status()).isEqualTo(ExamStatus.PUBLISHED);

            assertThatThrownBy(() -> saveMarks(mathsPaper, mark(ayesha, "90.00")))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("no longer be changed");
        }

        @Test
        @DisplayName("a published exam cannot be published again, edited or deleted")
        void publishedIsTerminal() {
            ExamResponse midTerm = exam("Mid-Term");
            ExamScheduleResponse mathsPaper = paper(midTerm, maths, "100.00");
            saveMarks(mathsPaper, mark(enrolledStudent("Ayesha"), "75.00"));
            as(() -> exams.publish(midTerm.id()));

            assertThatThrownBy(() -> as(() -> exams.publish(midTerm.id())))
                    .isInstanceOf(BusinessRuleException.class);

            assertThatThrownBy(() -> as(() -> exams.update(midTerm.id(), new ExamRequest(
                    "Renamed", ExamType.FINAL, null, EXAM_START, EXAM_END))))
                    .isInstanceOf(BusinessRuleException.class);

            assertThatThrownBy(() -> as(() -> {
                exams.delete(midTerm.id());
                return null;
            })).isInstanceOf(BusinessRuleException.class);
        }

        @Test
        @DisplayName("publishing cannot be done through the generic status endpoint")
        void statusEndpointCannotPublish() {
            ExamResponse midTerm = exam("Mid-Term");

            // Otherwise exam:manage alone would release results without
            // marks:publish.
            assertThatThrownBy(() -> as(() -> exams.changeStatus(
                    midTerm.id(), new ExamStatusRequest(ExamStatus.PUBLISHED))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("publish endpoint");
        }

        @Test
        @DisplayName("working states can move freely")
        void workingStatesAreFlexible() {
            ExamResponse midTerm = exam("Mid-Term");

            assertThat(as(() -> exams.changeStatus(midTerm.id(),
                    new ExamStatusRequest(ExamStatus.SCHEDULED))).status())
                    .isEqualTo(ExamStatus.SCHEDULED);
            assertThat(as(() -> exams.changeStatus(midTerm.id(),
                    new ExamStatusRequest(ExamStatus.DRAFT))).status())
                    .isEqualTo(ExamStatus.DRAFT);
        }
    }

    @Nested
    @DisplayName("Results (EXM-5, EXM-7)")
    class Results {

        private ExamResponse midTerm;
        private ExamScheduleResponse mathsPaper;
        private ExamScheduleResponse sciencePaper;

        @BeforeEach
        void scheduleTwoPapers() {
            midTerm = exam("Mid-Term");
            mathsPaper = paper(midTerm, maths, "100.00");
            sciencePaper = paper(midTerm, science, "100.00");
        }

        @Test
        @DisplayName("totals, percentage and grade are derived from the marks")
        void computesTotals() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            saveMarks(mathsPaper, mark(ayesha, "80.00"));
            saveMarks(sciencePaper, mark(ayesha, "90.00"));

            StudentResultResponse result = as(() ->
                    results.studentResult(midTerm.id(), ayesha.id()));

            assertThat(result.totalMarks()).isEqualTo("170.00");
            assertThat(result.totalMaxMarks()).isEqualTo("200.00");
            assertThat(result.percentage()).isEqualTo("85.00");
            assertThat(result.grade()).isEqualTo("A");
            assertThat(result.passed()).isTrue();
            assertThat(result.subjectsPassed()).isEqualTo(2);
        }

        @Test
        @DisplayName("last year's exam still shows the class the student was in that year, after they moved up")
        void pastYearUsesThatYearsClass() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            saveMarks(mathsPaper, mark(ayesha, "80.00"));
            saveMarks(sciencePaper, mark(ayesha, "90.00"));

            // Next year becomes current and Ayesha moves up to Grade 6.
            as(() -> {
                AcademicSession thisYear = sessionRepository.findByCurrentTrue().orElseThrow();
                thisYear.setCurrent(false);
                sessionRepository.saveAndFlush(thisYear);
                return sessionRepository.saveAndFlush(new AcademicSession(
                        "2027-2028", LocalDate.of(2027, 4, 1), LocalDate.of(2028, 3, 31), true));
            });
            var six = as(() -> academics.createClass(new ClassRequest("Grade 6", 6, null)));
            var sixA = as(() -> academics.createSection(six.id(), new SectionRequest("A", 40, null)));
            as(() -> enrollments.enrol(new EnrollmentRequest(ayesha.id(), sixA.id(), null, null)));

            StudentResultResponse result = as(() -> results.studentResult(midTerm.id(), ayesha.id()));
            assertThat(result.className()).isEqualTo("Grade 5");
            assertThat(result.percentage()).isEqualTo("85.00");
            assertThat(as(() -> results.classResults(midTerm.id(), section.id())).results())
                    .extracting(StudentResultResponse::studentName).containsExactly("Ayesha Pupil");
        }

        @Test
        @DisplayName("failing any subject fails the result, however high the percentage")
        void oneFailFailsTheResult() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            saveMarks(mathsPaper, mark(ayesha, "100.00"));
            saveMarks(sciencePaper, mark(ayesha, "30.00"));

            StudentResultResponse result = as(() ->
                    results.studentResult(midTerm.id(), ayesha.id()));

            // 65% overall, which is a B, but Science was below the 40 pass mark.
            assertThat(result.percentage()).isEqualTo("65.00");
            assertThat(result.subjectsFailed()).isEqualTo(1);
            assertThat(result.passed()).isFalse();
        }

        @Test
        @DisplayName("an absent paper is excluded from the denominator, not scored zero")
        void absentDoesNotCountAsZero() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            saveMarks(mathsPaper, mark(ayesha, "80.00"));
            saveMarks(sciencePaper, absent(ayesha));

            StudentResultResponse result = as(() ->
                    results.studentResult(midTerm.id(), ayesha.id()));

            // 80 out of 100, not 80 out of 200. Counting the missed paper as
            // zero would make an illness look like a failure.
            assertThat(result.totalMarks()).isEqualTo("80.00");
            assertThat(result.totalMaxMarks()).isEqualTo("100.00");
            assertThat(result.percentage()).isEqualTo("80.00");
            assertThat(result.subjectsAbsent()).isEqualTo(1);
        }

        @Test
        @DisplayName("ranks order the section by percentage")
        void ranksBySection() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            StudentDetail bilal = enrolledStudent("Bilal");
            StudentDetail chand = enrolledStudent("Chand");

            saveMarks(mathsPaper, mark(ayesha, "90.00"), mark(bilal, "70.00"), mark(chand, "50.00"));
            saveMarks(sciencePaper, mark(ayesha, "90.00"), mark(bilal, "70.00"), mark(chand, "50.00"));

            ClassResultResponse classResults = as(() ->
                    results.classResults(midTerm.id(), section.id()));

            assertThat(classResults.results())
                    .extracting(r -> r.studentName() + "=" + r.sectionRank())
                    .contains("Ayesha Pupil=1", "Bilal Pupil=2", "Chand Pupil=3");
            assertThat(classResults.classAverage()).isEqualTo("70.00");
        }

        @Test
        @DisplayName("EXM-7: a tie shares a rank and the next position is skipped")
        void tiesShareARank() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            StudentDetail bilal = enrolledStudent("Bilal");
            StudentDetail chand = enrolledStudent("Chand");

            saveMarks(mathsPaper, mark(ayesha, "90.00"), mark(bilal, "90.00"), mark(chand, "50.00"));
            saveMarks(sciencePaper, mark(ayesha, "90.00"), mark(bilal, "90.00"), mark(chand, "50.00"));

            ClassResultResponse classResults = as(() ->
                    results.classResults(midTerm.id(), section.id()));

            // Standard competition ranking: 1, 1, 3. Handing out 1st and 2nd
            // arbitrarily between equal marks is what parents dispute.
            assertThat(classResults.results())
                    .extracting(r -> r.studentName() + "=" + r.sectionRank())
                    .contains("Ayesha Pupil=1", "Bilal Pupil=1", "Chand Pupil=3");
        }

        @Test
        @DisplayName("a student with no marks is left unranked, not placed last")
        void unmarkedStudentsAreUnranked() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            StudentDetail ghost = enrolledStudent("Ghost");

            saveMarks(mathsPaper, mark(ayesha, "90.00"));

            ClassResultResponse classResults = as(() ->
                    results.classResults(midTerm.id(), section.id()));

            assertThat(classResults.results())
                    .filteredOn(r -> r.studentName().startsWith("Ghost"))
                    .singleElement()
                    .satisfies(r -> {
                        assertThat(r.sectionRank()).isNull();
                        // No marks is no result -- not 0% and the bottom grade.
                        assertThat(r.grade()).isNull();
                        assertThat(r.passed()).isFalse();
                    });

            assertThat(classResults.results())
                    .filteredOn(r -> r.studentName().startsWith("Ayesha"))
                    .singleElement()
                    .satisfies(r -> assertThat(r.sectionRank()).isEqualTo(1));
        }

        @Test
        @DisplayName("percentages map onto the school's own grade bands")
        void gradesComeFromBands() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            saveMarks(mathsPaper, mark(ayesha, "55.00"));
            saveMarks(sciencePaper, mark(ayesha, "55.00"));

            assertThat(as(() -> results.studentResult(midTerm.id(), ayesha.id())).grade())
                    .isEqualTo("C");
        }
    }

    @Nested
    @DisplayName("Grade bands (EXM-6)")
    class GradeBands {

        @Test
        @DisplayName("overlapping bands are rejected")
        void rejectsOverlap() {
            // 80-100 already exists from the fixture.
            assertThatThrownBy(() -> band("A+", "85.00", "95.00", true))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("overlaps");
        }

        @Test
        @DisplayName("a duplicate grade code is rejected")
        void rejectsDuplicateGrade() {
            assertThatThrownBy(() -> band("A", "100.00", "100.00", true))
                    .isInstanceOf(DuplicateResourceException.class);
        }

        @Test
        @DisplayName("bands are listed highest first")
        void listsHighestFirst() {
            assertThat(as(() -> grading.list()))
                    .extracting(b -> b.grade())
                    .containsExactly("A", "B", "C", "F");
        }

        private String gradeOf(String percentage) {
            return as(() -> grading.gradeFor(grading.allBands(), new BigDecimal(percentage))
                    .map(GradeBand::getGrade).orElse(null));
        }

        @Test
        @DisplayName("applying CBSE replaces the whole scale with its nine grades")
        void appliesCbsePreset() {
            var bands = as(() -> grading.applyPreset(GradingPreset.CBSE));

            assertThat(bands).extracting(b -> b.grade())
                    .containsExactly("A1", "A2", "B1", "B2", "C1", "C2", "D", "E1", "E2");
            assertThat(bands.getFirst().gradePoint()).isEqualTo("10.00");
            assertThat(bands).filteredOn(b -> !b.passing())
                    .extracting(b -> b.grade()).containsExactly("E1", "E2");
        }

        @Test
        @DisplayName("a percentage between two published ranges takes the lower band, never no grade")
        void floorMatchingClosesGaps() {
            as(() -> grading.applyPreset(GradingPreset.CBSE));

            assertThat(gradeOf("100.00")).isEqualTo("A1");
            assertThat(gradeOf("91.00")).isEqualTo("A1");
            assertThat(gradeOf("90.50")).isEqualTo("A2");   // between 81-90 and 91-100
            assertThat(gradeOf("32.99")).isEqualTo("E1");
            assertThat(gradeOf("33.00")).isEqualTo("D");
            assertThat(gradeOf("0.00")).isEqualTo("E2");
        }

        @Test
        @DisplayName("Karnataka State Board: 35 passes, 34.99 does not")
        void appliesKarnatakaPreset() {
            as(() -> grading.applyPreset(GradingPreset.KARNATAKA_STATE));

            assertThat(gradeOf("89.50")).isEqualTo("A");
            assertThat(gradeOf("90.00")).isEqualTo("A+");
            assertThat(gradeOf("35.00")).isEqualTo("C");
            assertThat(gradeOf("34.99")).isEqualTo("D");
            assertThat(as(() -> grading.allBands()).stream()
                    .filter(b -> b.getGrade().equals("D")).findFirst().orElseThrow().isPassing())
                    .isFalse();
        }

        @Test
        @DisplayName("a preset can be applied again, and the copied bands stay editable")
        void presetIsACopyTheSchoolOwns() {
            as(() -> grading.applyPreset(GradingPreset.KARNATAKA_STATE));
            var again = as(() -> grading.applyPreset(GradingPreset.KARNATAKA_STATE));
            assertThat(again).hasSize(7);

            var aPlus = again.getFirst();
            as(() -> grading.update(aPlus.id(), new GradeBandRequest(
                    "A+", new BigDecimal("95.00"), new BigDecimal("100.00"),
                    null, "Top of the class", true)));

            assertThat(gradeOf("92.00")).isEqualTo("A");
        }

        @Test
        @DisplayName("with no band low enough, there is no grade rather than an invented one")
        void noBandNoGrade() {
            // Start from a scale whose lowest band begins at 50.
            as(() -> {
                grading.allBands().forEach(b -> grading.delete(b.getUuid()));
                return null;
            });
            band("A", "50.00", "100.00", true);

            assertThat(gradeOf("49.99")).isNull();
            assertThat(gradeOf("50.00")).isEqualTo("A");
        }
    }

    @Nested
    @DisplayName("Marks authorisation")
    class MarksAuthorisation {

        private ExamResponse midTerm;
        private ExamScheduleResponse mathsPaper;
        private ExamScheduleResponse sciencePaper;

        @BeforeEach
        void scheduleTwoPapers() {
            midTerm = exam("Mid-Term");
            mathsPaper = paper(midTerm, maths, "100.00");
            sciencePaper = paper(midTerm, science, "100.00");
        }

        /** Hires a teacher with a real TEACHER login and returns their user id. */
        private Long hireTeacher(String firstName) {
            String email = firstName.toLowerCase()
                    + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test";

            as(() -> staffService.hire(new StaffRequest(
                    firstName, "Teacher", Gender.FEMALE, "+923001234567", "Teacher",
                    StaffType.TEACHING, LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20),
                    null, null, null, null, "Mathematics", "MSc", 8,
                    new BigDecimal("75000.00"),
                    new CreateLoginRequest(email, "TeacherPass12345", "TEACHER"))));

            return as(() -> userRepository.findAllByEmail(email)).getFirst().getId();
        }

        private UUID staffIdOf(String firstName) {
            return as(() -> staffService.listAvailableTeachers()).stream()
                    .filter(s -> s.firstName().equals(firstName))
                    .findFirst().orElseThrow().id();
        }

        @Test
        @DisplayName("an unassigned teacher cannot open the grid")
        void unassignedTeacherIsRefused() {
            enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacher("Hina");

            signInAsExisting(teacherUserId);

            assertThatThrownBy(() -> as(() -> marks.marksSheet(mathsPaper.id(), section.id())))
                    .isInstanceOf(MarksAuthorizer.MarksAccessDeniedException.class);
        }

        @Test
        @DisplayName("the assigned subject teacher may enter marks")
        void assignedTeacherMayEnterMarks() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacher("Sana");
            UUID sana = staffIdOf("Sana");

            as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana, section.id(), maths.id())));

            signInAsExisting(teacherUserId);

            assertThat(as(() -> marks.marksSheet(mathsPaper.id(), section.id())).students())
                    .hasSize(1);
            assertThat(as(() -> marks.save(
                    new SaveMarksRequest(mathsPaper.id(), List.of(mark(ayesha, "75.00"))),
                    section.id())).created()).isEqualTo(1);
        }

        @Test
        @DisplayName("a teacher assigned one subject cannot mark another")
        void subjectBoundaryIsEnforced() {
            enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacher("Sana");
            UUID sana = staffIdOf("Sana");

            as(() -> assignments.assign(
                    new TeacherAssignmentRequest(sana, section.id(), maths.id())));

            signInAsExisting(teacherUserId);

            // This is the rule that is stricter than attendance: marks are
            // subject expertise, not a register the form tutor owns.
            assertThatThrownBy(() -> as(() -> marks.marksSheet(sciencePaper.id(), section.id())))
                    .isInstanceOf(MarksAuthorizer.MarksAccessDeniedException.class);
        }

        @Test
        @DisplayName("being the class teacher alone does not grant marks entry")
        void classTeacherAloneIsNotEnough() {
            enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacher("Sana");
            UUID sana = staffIdOf("Sana");

            as(() -> academics.updateSection(section.id(),
                    new SectionRequest("A", 40, sana)));

            signInAsExisting(teacherUserId);

            // Attendance would allow this; marks deliberately do not.
            assertThatThrownBy(() -> as(() -> marks.marksSheet(mathsPaper.id(), section.id())))
                    .isInstanceOf(MarksAuthorizer.MarksAccessDeniedException.class);
        }

        @Test
        @DisplayName("papers to mark: a teacher sees only their own papers, with how many students have a mark")
        void papersToMarkListsOnlyTheirOwn() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            enrolledStudent("Bilal");
            Long teacherUserId = hireTeacher("Sana");
            UUID sana = staffIdOf("Sana");
            as(() -> assignments.assign(new TeacherAssignmentRequest(sana, section.id(), maths.id())));
            signInAsExisting(teacherUserId);

            // Maths only: Science is not hers.
            List<com.schoolmanagement.exams.dto.PaperToMark> before = as(() -> papersToMark.mine());
            assertThat(before).extracting(com.schoolmanagement.exams.dto.PaperToMark::scheduleId)
                    .containsExactly(mathsPaper.id());
            assertThat(before.getFirst().sectionId()).isEqualTo(section.id());
            assertThat(before.getFirst().entered()).isZero();
            assertThat(before.getFirst().total()).isEqualTo(2);

            as(() -> marks.save(new SaveMarksRequest(mathsPaper.id(), List.of(mark(ayesha, "75.00"))), section.id()));
            assertThat(as(() -> papersToMark.mine()).getFirst().entered()).isEqualTo(1);
        }

        @Test
        @DisplayName("papers to mark: none for a login with no teaching assignment, such as an administrator")
        void papersToMarkIsEmptyWithoutAssignments() {
            enrolledStudent("Ayesha");
            // Still signed in as the school admin, who has no staff record.
            assertThat(as(() -> papersToMark.mine())).isEmpty();

            Long teacherUserId = hireTeacher("Hina");
            signInAsExisting(teacherUserId);
            assertThat(as(() -> papersToMark.mine())).isEmpty();
        }

        @Test
        @DisplayName("papers to mark: a published exam takes no more marks, so its papers are not listed")
        void papersToMarkLeavesOutPublishedExams() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacher("Sana");
            UUID sana = staffIdOf("Sana");
            as(() -> assignments.assign(new TeacherAssignmentRequest(sana, section.id(), maths.id())));
            ExamResponse unitTest = exam("Unit Test");
            ExamScheduleResponse unitMaths = paper(unitTest, maths, "50.00");
            as(() -> marks.save(new SaveMarksRequest(unitMaths.id(), List.of(mark(ayesha, "40.00"))), section.id()));
            as(() -> exams.publish(unitTest.id()));

            signInAsExisting(teacherUserId);
            assertThat(as(() -> papersToMark.mine())).extracting(com.schoolmanagement.exams.dto.PaperToMark::scheduleId)
                    .containsExactly(mathsPaper.id());
        }

        @Test
        @DisplayName("with no authenticated user, marks entry is refused")
        void anonymousIsRefused() {
            enrolledStudent("Ayesha");
            SecurityContextHolder.clearContext();

            assertThatThrownBy(() -> as(() -> marks.marksSheet(mathsPaper.id(), section.id())))
                    .isInstanceOf(MarksAuthorizer.MarksAccessDeniedException.class);
        }

        @Test
        @DisplayName("EXM-8: unpublished results are hidden from anyone without result:read")
        void unpublishedResultsAreStaffOnly() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            saveMarks(mathsPaper, mark(ayesha, "75.00"));

            // A login with no result:read at all -- the closest this phase has
            // to a parent account until the portal is built.
            signInAs("STAFF", "reception");

            assertThatThrownBy(() -> as(() -> results.classResults(midTerm.id(), section.id())))
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining("No published results");
        }
    }
}
