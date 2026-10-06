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
import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.GradeBandRequest;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.exams.print.CombinedResultService;
import com.schoolmanagement.exams.print.ExamPrintController;
import com.schoolmanagement.exams.print.ExamPrintService;
import com.schoolmanagement.exams.print.ExamPrints;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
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
 * The combined result card (STEP 2F-b), against a known Grade 5 A.
 *
 * <p>Half-Yearly (weightage 40, 1-10 Sept 2026) sets Maths and Science, each
 * out of 100 with 40 to pass. The Final (weightage 60, 21-25 Sept) sets Maths
 * out of 100 (40), Science out of 50 (20) and English out of 100 (40); English
 * is not in the Half-Yearly.
 *
 * <pre>
 *          HY Maths  HY Sci  F Maths  F Sci/50  F Eng
 * Ravi        72       30      81       48        70
 * Asha        30       90      35       45        80
 * Kiran     Absent     50      90       30        60
 * </pre>
 *
 * Ravi: Maths 28.8 + 48.6 = 77.40; Science 12 + 57.6 = 69.60 (he failed it in
 * the Half-Yearly, but passes it combined); English 70 of the Final's 60 =
 * 70.00. Total 217.00 of 300 = 72.33%. Asha: Maths 12 + 21 = 33.00, below 40:
 * a Fail; Science 36 + 54 = 90; English 80; 203 of 300 = 67.67%. Kiran: a
 * Maths paper marked Absent, so Incomplete.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Combined result card")
class CombinedResultTest {

    private static final LocalDate SESSION_START = LocalDate.of(2026, 4, 1);
    private static final LocalDate HY_START = LocalDate.of(2026, 9, 1);
    private static final LocalDate HY_END = LocalDate.of(2026, 9, 10);
    private static final LocalDate FINAL_START = LocalDate.of(2026, 9, 21);
    private static final LocalDate FINAL_END = LocalDate.of(2026, 9, 25);

    @Autowired private CombinedResultService combined;
    @Autowired private ExamPrintService prints;
    @Autowired private ExamPrintController controller;
    @Autowired private ExamService exams;
    @Autowired private ExamRepository examRepository;
    @Autowired private MarksService marks;
    @Autowired private GradingService grading;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private AttendanceService attendance;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private ClassResponse grade5;
    private SectionResponse fiveA;
    private SubjectResponse maths;
    private SubjectResponse science;
    private SubjectResponse english;
    private ExamResponse halfYearly;
    private ExamResponse finalExam;
    private StudentDetail ravi;
    private StudentDetail asha;
    private StudentDetail kiran;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Combined");
        signInAs(schoolId, "SCHOOL_ADMIN");
        as(() -> sessionRepository.save(new AcademicSession("2026-2027", SESSION_START, LocalDate.of(2027, 3, 31), true)));

        grade5 = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        fiveA = as(() -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
        maths = as(() -> academics.createSubject(new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
        science = as(() -> academics.createSubject(new SubjectRequest("Science", "SCI", SubjectType.CORE)));
        english = as(() -> academics.createSubject(new SubjectRequest("English", "ENG", SubjectType.CORE)));
        for (SubjectResponse s : List.of(maths, science, english)) {
            as(() -> academics.addSubjectToClass(grade5.id(), new ClassSubjectRequest(s.id(), 100, 40, false)));
        }
        band("A", "80.00", "100.00", "Excellent", true);
        band("B", "60.00", "79.99", "Very good", true);
        band("C", "40.00", "59.99", "Good", true);
        band("F", "0.00", "39.99", "Needs improvement", false);

        ravi = admit("Ravi", "1");
        asha = admit("Asha", "2");
        kiran = admit("Kiran", "3");

        halfYearly = exam("Half-Yearly", "40", HY_START, HY_END);
        ExamScheduleResponse hyMaths = paper(halfYearly, maths, HY_START, "100", "40");
        ExamScheduleResponse hyScience = paper(halfYearly, science, HY_START, "100", "40");
        save(hyMaths, mark(ravi, "72"), mark(asha, "30"), new MarkEntry(kiran.id(), null, true, "Fever"));
        save(hyScience, mark(ravi, "30"), mark(asha, "90"), mark(kiran, "50"));

        finalExam = exam("Final", "60", FINAL_START, FINAL_END);
        ExamScheduleResponse fMaths = paper(finalExam, maths, FINAL_START, "100", "40");
        ExamScheduleResponse fScience = paper(finalExam, science, FINAL_START, "50", "20");
        ExamScheduleResponse fEnglish = paper(finalExam, english, FINAL_START, "100", "40");
        save(fMaths, mark(ravi, "81"), mark(asha, "35"), mark(kiran, "90"));
        save(fScience, mark(ravi, "48"), mark(asha, "45"), mark(kiran, "30"));
        save(fEnglish, mark(ravi, "70"), mark(asha, "80"), mark(kiran, "60"));

        register(HY_START, entry(ravi, AttendanceStatus.PRESENT), entry(asha, AttendanceStatus.HALF_DAY));
        register(FINAL_START, entry(ravi, AttendanceStatus.PRESENT), entry(asha, AttendanceStatus.PRESENT));

        as(() -> exams.publish(halfYearly.id()));
        as(() -> exams.publish(finalExam.id()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private ExamPrints.CombinedResult both() {
        return as(() -> combined.combined(fiveA.id(), List.of(halfYearly.id(), finalExam.id()), null));
    }

    // ----------------------------------------------------------------- tests

    @Test
    @DisplayName("each subject: every exam's mark scaled by its weightage, out of 100")
    void weightedSums() {
        ExamPrints.CombinedResult card = both();

        assertThat(card.exams()).extracting(ExamPrints.CombinedExam::name, ExamPrints.CombinedExam::weightage)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Half-Yearly", "40.00"),
                        org.assertj.core.groups.Tuple.tuple("Final", "60.00"));
        assertThat(card.weightageTotal()).isEqualTo("100.00");
        assertThat(card.weightedAverage()).isFalse();
        assertThat(card.sessionName()).isEqualTo("2026-2027");

        ExamPrints.CombinedCard r = card(card, ravi);
        assertThat(subject(r, maths).obtained()).isEqualTo("77.40");
        assertThat(subject(r, maths).total()).isEqualTo("100.00");
        assertThat(subject(r, maths).minimum()).isEqualTo("40.00");
        // Each exam's own mark, as on its marksheet.
        assertThat(subject(r, maths).marks()).extracting(ExamPrints.CombinedMark::marksObtained, ExamPrints.CombinedMark::maxMarks)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("72.00", "100.00"),
                        org.assertj.core.groups.Tuple.tuple("81.00", "100.00"));
        // Science: out of 100 in one exam and 50 in the other; the pass mark the same way.
        assertThat(subject(r, science).obtained()).isEqualTo("69.60");
        assertThat(subject(r, science).minimum()).isEqualTo("40.00");
        assertThat(r.totalObtained()).isEqualTo("217.00");
        assertThat(r.totalMarks()).isEqualTo("300.00");
        assertThat(r.percentage()).isEqualTo("72.33");
    }

    @Test
    @DisplayName("a subject one exam did not set is divided by the weight of the exams that had it, and noted")
    void subjectNotSetInAnExam() {
        ExamPrints.CombinedResult card = both();

        ExamPrints.CombinedSubject eng = subject(card(card, ravi), english);
        // 70 of 100 in the Final alone: 70, not 70 x 60% = 42.
        assertThat(eng.obtained()).isEqualTo("70.00");
        assertThat(eng.minimum()).isEqualTo("40.00");
        assertThat(eng.marks().getFirst().set()).isFalse();
        assertThat(eng.marks().get(1).set()).isTrue();
        assertThat(card.notSet()).containsExactly(new ExamPrints.NotSetNote("English", List.of("Half-Yearly")));
    }

    @Test
    @DisplayName("a subject passes when its combined mark reaches the combined minimum, even after failing one exam")
    void passRule() {
        ExamPrints.CombinedResult card = both();

        // Ravi failed Science in the Half-Yearly (30 of 100) but passes it combined.
        ExamPrints.CombinedCard r = card(card, ravi);
        assertThat(subject(r, science).passed()).isTrue();
        assertThat(r.outcome()).isEqualTo(ResultOutcome.PASS);

        // Asha: Maths 33.00 of a 40 minimum fails it, and so the result.
        ExamPrints.CombinedCard a = card(card, asha);
        assertThat(subject(a, maths).obtained()).isEqualTo("33.00");
        assertThat(subject(a, maths).passed()).isFalse();
        assertThat(a.outcome()).isEqualTo(ResultOutcome.FAIL);
        assertThat(a.percentage()).isEqualTo("67.67");
    }

    @Test
    @DisplayName("grade and remark come from the school's grade bands, per subject and overall")
    void gradesAndRemarks() {
        ExamPrints.CombinedCard r = card(both(), ravi);
        assertThat(subject(r, maths).grade()).isEqualTo("B");
        assertThat(subject(r, maths).remark()).isEqualTo("Very good");
        assertThat(r.grade()).isEqualTo("B");
        assertThat(r.remark()).isEqualTo("Very good");
        assertThat(subject(card(both(), asha), maths).remark()).isEqualTo("Needs improvement");
    }

    @Test
    @DisplayName("an Absent paper in any chosen exam makes the card Incomplete, with no position")
    void incomplete() {
        as(() -> prints.updateSettings(new ExamPrints.Settings(true)));
        ExamPrints.CombinedCard k = card(both(), kiran);

        assertThat(k.outcome()).isEqualTo(ResultOutcome.INCOMPLETE);
        assertThat(subject(k, maths).absent()).isTrue();
        assertThat(subject(k, maths).obtained()).isNull();
        assertThat(subject(k, maths).passed()).isNull();
        assertThat(subject(k, maths).marks().getFirst().absent()).isTrue();
        assertThat(k.position()).isNull();
    }

    @Test
    @DisplayName("positions only with the school's setting on: by combined percentage, Incomplete unranked")
    void positions() {
        assertThat(both().cards()).extracting(ExamPrints.CombinedCard::position).containsOnlyNulls();
        assertThat(both().showPosition()).isFalse();

        as(() -> prints.updateSettings(new ExamPrints.Settings(true)));
        ExamPrints.CombinedResult card = both();
        assertThat(card.showPosition()).isTrue();
        assertThat(card(card, ravi).position()).isEqualTo(1);
        assertThat(card(card, asha).position()).isEqualTo(2);
        assertThat(card(card, kiran).position()).isNull();
    }

    @Test
    @DisplayName("positions are shared on a tie")
    void tiedPositions() {
        ExamResponse unit = exam("Unit Test", "100", HY_START, HY_END);
        ExamScheduleResponse p = paper(unit, maths, HY_START, "50", "20");
        save(p, mark(ravi, "40"), mark(asha, "40"), mark(kiran, "30"));
        as(() -> exams.publish(unit.id()));
        as(() -> prints.updateSettings(new ExamPrints.Settings(true)));

        ExamPrints.CombinedResult card = as(() -> combined.combined(fiveA.id(), List.of(unit.id()), null));
        assertThat(card.cards()).extracting(ExamPrints.CombinedCard::name, ExamPrints.CombinedCard::position)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Ravi Rao", 1),
                        org.assertj.core.groups.Tuple.tuple("Asha Rao", 1),
                        org.assertj.core.groups.Tuple.tuple("Kiran Rao", 3));
    }

    @Test
    @DisplayName("weightages that do not add up to 100 make a weighted average, and the card says so")
    void weightedAverage() {
        ExamPrints.CombinedResult card = as(() -> combined.combined(fiveA.id(), List.of(halfYearly.id()), null));

        assertThat(card.weightageTotal()).isEqualTo("40.00");
        assertThat(card.weightedAverage()).isTrue();
        // 72 x 40 / 40: the mark itself, not 28.8.
        assertThat(subject(card(card, ravi), maths).obtained()).isEqualTo("72.00");
    }

    @Test
    @DisplayName("attendance from the session's start to the last chosen exam's end, as on the marksheet")
    void attendanceToTheLastExam() {
        ExamPrints.CombinedResult card = both();
        assertThat(card.attendanceFrom()).isEqualTo(SESSION_START);
        assertThat(card.attendanceTo()).isEqualTo(FINAL_END);
        assertThat(card(card, ravi).attended()).isEqualTo("2");
        assertThat(card(card, ravi).recordedDays()).isEqualTo(2);
        assertThat(card(card, asha).attended()).isEqualTo("1.5");
        // Nothing in the register for Kiran: "Attendance not recorded".
        assertThat(card(card, kiran).recordedDays()).isZero();
    }

    @Test
    @DisplayName("one student on their own; someone not in the section is not found")
    void oneStudent() {
        assertThat(as(() -> combined.combined(fiveA.id(), List.of(halfYearly.id(), finalExam.id()), asha.id())).cards())
                .singleElement().satisfies(c -> assertThat(c.name()).isEqualTo("Asha Rao"));
        assertThatThrownBy(() -> as(() -> combined.combined(fiveA.id(), List.of(halfYearly.id()), UUID.randomUUID())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("refused: no exams, an unpublished exam, a weightage of 0, an exam from another session")
    void refusals() {
        assertThatThrownBy(() -> as(() -> combined.combined(fiveA.id(), List.of(), null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("at least one exam");

        ExamResponse draft = exam("Unit Test", "20", HY_START, HY_END);
        assertThatThrownBy(() -> as(() -> combined.combined(fiveA.id(), List.of(halfYearly.id(), draft.id()), null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("not published");

        ExamResponse practice = exam("Practice", "0", HY_START, HY_END);
        save(paper(practice, maths, HY_START, "10", "4"), mark(ravi, "8"));
        as(() -> exams.publish(practice.id()));
        assertThatThrownBy(() -> as(() -> combined.combined(fiveA.id(), List.of(practice.id()), null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("weightage of 0");

        UUID lastYear = as(() -> {
            AcademicSession old = sessionRepository.save(
                    new AcademicSession("2025-2026", LocalDate.of(2025, 4, 1), LocalDate.of(2026, 3, 31), false));
            Exam exam = new Exam(old, "Annual 2025", ExamType.FINAL, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10));
            exam.publish(null);
            return examRepository.save(exam).getUuid();
        });
        assertThatThrownBy(() -> as(() -> combined.combined(fiveA.id(), List.of(lastYear), null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("another session");
    }

    @Test
    @DisplayName("a chosen exam with no papers for the class is left out and named; with none at all, refused")
    void examWithoutPapers() {
        // Sports Day sets a paper for Grade 6 only.
        ClassResponse grade6 = as(() -> academics.createClass(new ClassRequest("Grade 6", 6, null)));
        as(() -> academics.addSubjectToClass(grade6.id(), new ClassSubjectRequest(english.id(), 100, 40, false)));
        ExamResponse empty = exam("Sports Day", "10", HY_START, HY_END);
        SectionResponse sixA = as(() -> academics.createSection(grade6.id(), new SectionRequest("A", 40, null)));
        StudentDetail meena = as(() -> students.admit(new StudentRequest(
                "Meena", "Rao", LocalDate.of(2014, 1, 1), Gender.OTHER, LocalDate.of(2024, 4, 1), null, null, null, null,
                null, null, null, null, null, List.of(), null, null)));
        as(() -> enrollments.enrol(new EnrollmentRequest(meena.id(), sixA.id(), "1", null)));
        ExamScheduleResponse sixPaper = as(() -> exams.addSchedule(empty.id(), new ExamScheduleRequest(grade6.id(),
                english.id(), HY_START, null, null, new BigDecimal("100"), new BigDecimal("40"), null)));
        as(() -> marks.save(new SaveMarksRequest(sixPaper.id(), List.of(mark(meena, "60"))), sixA.id()));
        as(() -> exams.publish(empty.id()));

        ExamPrints.CombinedResult card = as(() -> combined.combined(fiveA.id(),
                List.of(halfYearly.id(), finalExam.id(), empty.id()), null));
        assertThat(card.leftOut()).containsExactly("Sports Day");
        assertThat(card.exams()).hasSize(2);
        assertThat(card.weightageTotal()).isEqualTo("100.00");

        assertThatThrownBy(() -> as(() -> combined.combined(fiveA.id(), List.of(empty.id()), null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("has papers");
    }

    @Test
    @DisplayName("a teacher prints it; an accountant cannot")
    void permissions() {
        signInAs(schoolId, "TEACHER");
        assertThat(as(() -> controller.combined(fiveA.id(), List.of(halfYearly.id()), null)).getBody().cards()).hasSize(3);

        signInAs(schoolId, "ACCOUNTANT");
        assertThatThrownBy(() -> as(() -> controller.combined(fiveA.id(), List.of(halfYearly.id()), null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("another school cannot print this school's combined result")
    void schoolsKeptApart() {
        Long other = newSchool("Other");
        signInAs(other, "SCHOOL_ADMIN");
        assertThatThrownBy(() -> in(other, () -> combined.combined(fiveA.id(), List.of(halfYearly.id()), null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------------------------------------------------------------- fixtures

    private static ExamPrints.CombinedCard card(ExamPrints.CombinedResult result, StudentDetail who) {
        return result.cards().stream().filter(c -> c.studentId().equals(who.id())).findFirst().orElseThrow();
    }

    private static ExamPrints.CombinedSubject subject(ExamPrints.CombinedCard card, SubjectResponse subject) {
        return card.subjects().stream().filter(s -> s.subjectId().equals(subject.id())).findFirst().orElseThrow();
    }

    private StudentDetail admit(String first, String roll) {
        StudentDetail s = as(() -> students.admit(new StudentRequest(
                first, "Rao", LocalDate.of(2015, 1, 1), Gender.OTHER, LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));
        as(() -> enrollments.enrol(new EnrollmentRequest(s.id(), fiveA.id(), roll, null)));
        return s;
    }

    private ExamResponse exam(String name, String weightage, LocalDate start, LocalDate end) {
        return as(() -> exams.create(new ExamRequest(name, ExamType.MIDTERM, new BigDecimal(weightage), start, end)));
    }

    private ExamScheduleResponse paper(ExamResponse exam, SubjectResponse subject, LocalDate on, String max, String pass) {
        return as(() -> exams.addSchedule(exam.id(), new ExamScheduleRequest(
                grade5.id(), subject.id(), on, null, null, new BigDecimal(max), new BigDecimal(pass), null)));
    }

    private void save(ExamScheduleResponse paper, MarkEntry... entries) {
        as(() -> marks.save(new SaveMarksRequest(paper.id(), List.of(entries)), fiveA.id()));
    }

    private static MarkEntry mark(StudentDetail who, String score) {
        return new MarkEntry(who.id(), new BigDecimal(score), false, null);
    }

    private static StudentAttendanceEntry entry(StudentDetail who, AttendanceStatus status) {
        return new StudentAttendanceEntry(who.id(), status, null);
    }

    private void register(LocalDate day, StudentAttendanceEntry... entries) {
        as(() -> attendance.mark(new MarkAttendanceRequest(fiveA.id(), day, List.of(entries), false)));
    }

    private void band(String grade, String min, String max, String remarks, boolean passing) {
        as(() -> grading.create(new GradeBandRequest(grade, new BigDecimal(min), new BigDecimal(max), null, remarks, passing)));
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "CR" + u, "cr" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private void signInAs(Long school, String roleCode) {
        Long userId = in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Exam", "Office");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
