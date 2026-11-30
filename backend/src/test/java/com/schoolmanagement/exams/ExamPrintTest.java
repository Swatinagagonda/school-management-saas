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
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.HolidayType;
import com.schoolmanagement.attendance.dto.HolidayRequest;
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
import com.schoolmanagement.exams.dto.SubjectResultResponse;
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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The exam printouts (STEP 2F-a), against a known Grade 5 A.
 *
 * <p>The Half-Yearly runs 1-10 September 2026: Science on Tuesday the 1st,
 * Mathematics on Thursday the 3rd in Hall A; Grade 6 sits English on the 2nd.
 * Ravi (roll 1) and Asha (roll 2) were admitted in 2024; Kiran (roll 3) on
 * 1 September 2026. Maths: Asha 90, Ravi 90, Kiran absent. Science: Asha 70,
 * Ravi 80, Kiran 50. So Ravi 85%, Asha 80%, and Kiran Incomplete: a paper is
 * absent, so no pass, fail or position until it is entered.
 * Saturday the 5th is a school holiday; the week is Monday to Saturday.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Exam printouts")
class ExamPrintTest {

    private static final LocalDate SESSION_START = LocalDate.of(2026, 4, 1);
    private static final LocalDate EXAM_START = LocalDate.of(2026, 9, 1);
    private static final LocalDate EXAM_END = LocalDate.of(2026, 9, 10);
    private static final LocalDate HOLIDAY = LocalDate.of(2026, 9, 5);

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private ExamPrintService prints;
    @Autowired private ExamPrintController controller;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;
    @Autowired private GradingService grading;
    @Autowired private ResultService resultsService;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private AttendanceService attendance;
    @Autowired private AttendanceCalendarService calendar;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private ClassResponse grade5;
    private ClassResponse grade6;
    private SectionResponse fiveA;
    private SubjectResponse maths;
    private SubjectResponse science;
    private ExamResponse halfYearly;
    private StudentDetail asha;
    private StudentDetail ravi;
    private StudentDetail kiran;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Print");
        signInAs(schoolId, "SCHOOL_ADMIN");
        as(() -> sessionRepository.save(new AcademicSession("2026-2027", SESSION_START, LocalDate.of(2027, 3, 31), true)));

        grade5 = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        grade6 = as(() -> academics.createClass(new ClassRequest("Grade 6", 6, null)));
        fiveA = as(() -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
        as(() -> academics.createSection(grade6.id(), new SectionRequest("A", 40, null)));
        maths = as(() -> academics.createSubject(new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
        science = as(() -> academics.createSubject(new SubjectRequest("Science", "SCI", SubjectType.CORE)));
        SubjectResponse english = as(() -> academics.createSubject(new SubjectRequest("English", "ENG", SubjectType.CORE)));
        for (SubjectResponse s : List.of(maths, science)) {
            as(() -> academics.addSubjectToClass(grade5.id(), new ClassSubjectRequest(s.id(), 100, 40, false)));
        }
        as(() -> academics.addSubjectToClass(grade6.id(), new ClassSubjectRequest(english.id(), 100, 40, false)));
        band("A", "80.00", "100.00", true);
        band("B", "60.00", "79.99", true);
        band("C", "40.00", "59.99", true);
        band("F", "0.00", "39.99", false);

        ravi = admit("Ravi", LocalDate.of(2024, 4, 1), "1");
        asha = admit("Asha", LocalDate.of(2024, 4, 1), "2");
        kiran = admit("Kiran", EXAM_START, "3");

        halfYearly = exam("Half-Yearly");
        ExamScheduleResponse mathsPaper = paper(halfYearly, grade5, maths, LocalDate.of(2026, 9, 3),
                LocalTime.of(9, 30), LocalTime.of(12, 30), "Hall A");
        ExamScheduleResponse sciencePaper = paper(halfYearly, grade5, science, EXAM_START, null, null, null);
        paper(halfYearly, grade6, english, LocalDate.of(2026, 9, 2), null, null, null);
        save(mathsPaper, mark(asha, "90"), mark(ravi, "90"), new MarkEntry(kiran.id(), null, true, "Fever"));
        save(sciencePaper, mark(asha, "70"), mark(ravi, "80"), mark(kiran, "50"));

        as(() -> calendar.createHoliday(new HolidayRequest(HOLIDAY, "Founder's Day", HolidayType.SCHOOL, null)));
        register(EXAM_START, entry(asha, AttendanceStatus.PRESENT), entry(ravi, AttendanceStatus.HALF_DAY),
                entry(kiran, AttendanceStatus.PRESENT));
        register(LocalDate.of(2026, 9, 2), entry(asha, AttendanceStatus.LATE), entry(ravi, AttendanceStatus.ABSENT),
                entry(kiran, AttendanceStatus.PRESENT));

        as(() -> exams.publish(halfYearly.id()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // ----------------------------------------------------------------- tests

    @Test
    @DisplayName("the date sheet: every class's papers in date order, with day, time and room")
    void timetable() {
        ExamPrints.Timetable sheet = as(() -> prints.timetable(halfYearly.id(), null));

        assertThat(sheet.examName()).isEqualTo("Half-Yearly");
        assertThat(sheet.classes()).extracting(ExamPrints.ClassPapers::className).containsExactly("Grade 5", "Grade 6");
        assertThat(sheet.classes().getFirst().papers()).containsExactly(
                new ExamPrints.Paper(EXAM_START, "Tuesday", null, null, "Science", null, "100.00"),
                new ExamPrints.Paper(LocalDate.of(2026, 9, 3), "Thursday", LocalTime.of(9, 30), LocalTime.of(12, 30),
                        "Mathematics", "Hall A", "100.00"));

        assertThat(as(() -> prints.timetable(halfYearly.id(), grade6.id())).classes())
                .extracting(ExamPrints.ClassPapers::className).containsExactly("Grade 6");
    }

    @Test
    @DisplayName("admit cards: the section in roll order, each with the class's papers")
    void admitCards() {
        ExamPrints.AdmitCards cards = as(() -> prints.admitCards(halfYearly.id(), null, fiveA.id()));

        assertThat(cards.cards()).extracting(ExamPrints.AdmitCard::name, ExamPrints.AdmitCard::rollNumber)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Ravi Rao", "1"),
                        org.assertj.core.groups.Tuple.tuple("Asha Rao", "2"),
                        org.assertj.core.groups.Tuple.tuple("Kiran Rao", "3"));
        assertThat(cards.papers()).extracting(ExamPrints.Paper::subjectName).containsExactly("Science", "Mathematics");
        assertThat(as(() -> prints.admitCards(halfYearly.id(), grade5.id(), null)).cards()).hasSize(3);

        assertThatThrownBy(() -> as(() -> prints.admitCards(halfYearly.id(), null, null)))
                .isInstanceOf(BusinessRuleException.class);
        ExamResponse empty = exam("Unit Test");
        assertThatThrownBy(() -> as(() -> prints.admitCards(empty.id(), null, fiveA.id())))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("no papers");
    }

    @Test
    @DisplayName("marksheets: subjects with the section's highest, Absent on a missed paper, no position by default")
    void marksheets() {
        ExamPrints.Marksheets sheets = as(() -> prints.marksheets(halfYearly.id(), fiveA.id(), null));

        assertThat(sheets.showPosition()).isFalse();
        assertThat(sheets.sheets()).allSatisfy(s -> {
            assertThat(s.result().sectionRank()).isNull();
            assertThat(s.result().classRank()).isNull();
        });
        assertThat(sheets.highest()).containsEntry(maths.id(), "90.00").containsEntry(science.id(), "80.00");

        ExamPrints.Marksheet kiranSheet = sheet(sheets, kiran);
        SubjectResultResponse kiranMaths = kiranSheet.result().subjects().stream()
                .filter(s -> s.subjectId().equals(maths.id())).findFirst().orElseThrow();
        assertThat(kiranMaths.absent()).isTrue();
        assertThat(kiranMaths.marksObtained()).isNull();
        assertThat(kiranSheet.result().percentage()).isEqualTo("50.00");
        assertThat(kiranSheet.rollNumber()).isEqualTo("3");

        // One student on their own.
        assertThat(as(() -> prints.marksheets(halfYearly.id(), fiveA.id(), asha.id())).sheets())
                .singleElement().satisfies(s -> assertThat(s.result().studentName()).isEqualTo("Asha Rao"));
    }

    @Test
    @DisplayName("marksheet attendance: the session so far to the exam's end, from admission if later, holidays out")
    void attendanceOnMarksheet() {
        ExamPrints.Marksheets sheets = as(() -> prints.marksheets(halfYearly.id(), fiveA.id(), null));

        assertThat(sheets.attendanceFrom()).isEqualTo(SESSION_START);
        assertThat(sheets.attendanceTo()).isEqualTo(EXAM_END);

        // Present and late count one, a half day half.
        assertThat(sheet(sheets, asha).attended()).isEqualTo("2");
        assertThat(sheet(sheets, ravi).attended()).isEqualTo("0.5");
        assertThat(sheet(sheets, kiran).attended()).isEqualTo("2");

        // Every one of them has two days in the register.
        assertThat(sheets.sheets()).extracting(ExamPrints.Marksheet::recordedDays).containsOnly(2);

        // Kiran joined on 1 September: 1-10 Sept, Monday to Saturday, less the
        // holiday on the 5th and Sunday the 6th = 8 days.
        assertThat(sheet(sheets, kiran).workingDays()).isEqualTo(8);
        assertThat(sheet(sheets, kiran).countedFrom()).isEqualTo(EXAM_START);
        assertThat(sheet(sheets, asha).countedFrom()).isEqualTo(SESSION_START);
        assertThat(sheet(sheets, asha).workingDays()).isEqualTo(workingDaysMondayToSaturday(SESSION_START, EXAM_END) - 1);
    }

    @Test
    @DisplayName("a student with nothing in the register has 0 recorded days, not 0 of N attended")
    void attendanceNotRecorded() {
        StudentDetail mira = admit("Mira", LocalDate.of(2024, 4, 1), "4");

        ExamPrints.Marksheet sheet = sheet(as(() -> prints.marksheets(halfYearly.id(), fiveA.id(), mira.id())), mira);
        assertThat(sheet.recordedDays()).isZero();
        assertThat(sheet.attended()).isEqualTo("0");
        assertThat(sheet.result().outcome()).isEqualTo(ResultOutcome.NO_MARKS);
    }

    @Test
    @DisplayName("with the school setting on, marksheets carry the position")
    void positionWhenTheSchoolWantsIt() {
        assertThat(as(() -> prints.settings()).showPositionOnMarksheet()).isFalse();
        as(() -> prints.updateSettings(new ExamPrints.Settings(true)));

        ExamPrints.Marksheets sheets = as(() -> prints.marksheets(halfYearly.id(), fiveA.id(), null));
        assertThat(sheets.showPosition()).isTrue();
        assertThat(sheet(sheets, ravi).result().sectionRank()).isEqualTo(1);
        assertThat(sheet(sheets, asha).result().sectionRank()).isEqualTo(2);
        // Incomplete: no position even with the setting on.
        assertThat(sheet(sheets, kiran).result().sectionRank()).isNull();
    }

    @Test
    @DisplayName("the tabulation sheet: every student and subject, and the top three")
    void tabulation() {
        ExamPrints.Tabulation sheet = as(() -> prints.tabulation(halfYearly.id(), fiveA.id()));

        assertThat(sheet.subjects()).extracting(ExamPrints.SubjectColumn::name).containsExactly("Mathematics", "Science");
        assertThat(sheet.rows()).hasSize(3);
        assertThat(sheet.rollNumbers()).containsEntry(ravi.id(), "1");
        assertThat(sheet.passed()).isEqualTo(2);
        assertThat(sheet.positionHolders()).containsExactly(
                new ExamPrints.PositionHolder(1, "Ravi Rao", ravi.admissionNumber(), "85.00"),
                new ExamPrints.PositionHolder(2, "Asha Rao", asha.admissionNumber(), "80.00"));
        assertThat(sheet.rows()).filteredOn(r -> r.studentId().equals(kiran.id())).singleElement()
                .satisfies(r -> {
                    assertThat(r.outcome()).isEqualTo(ResultOutcome.INCOMPLETE);
                    assertThat(r.sectionRank()).isNull();
                });
    }

    @Test
    @DisplayName("an Incomplete result moves nobody: the others are ranked as if it were not there")
    void incompleteMovesNobody() {
        // Kiran out-scores both on the paper he sat, but missed the other.
        ExamResponse unitTest = exam("Unit Test");
        ExamScheduleResponse m = paper(unitTest, grade5, maths, EXAM_START, null, null, null);
        ExamScheduleResponse sc = paper(unitTest, grade5, science, EXAM_START, null, null, null);
        save(m, mark(asha, "60"), mark(ravi, "70"), mark(kiran, "99"));
        save(sc, mark(asha, "60"), mark(ravi, "70"), new MarkEntry(kiran.id(), null, true, null));

        var results = as(() -> resultsService.classResults(unitTest.id(), fiveA.id())).results();
        assertThat(results).filteredOn(r -> r.studentId().equals(ravi.id())).singleElement()
                .satisfies(r -> assertThat(r.sectionRank()).isEqualTo(1));
        assertThat(results).filteredOn(r -> r.studentId().equals(asha.id())).singleElement()
                .satisfies(r -> assertThat(r.sectionRank()).isEqualTo(2));
        assertThat(results).filteredOn(r -> r.studentId().equals(kiran.id())).singleElement()
                .satisfies(r -> {
                    assertThat(r.outcome()).isEqualTo(ResultOutcome.INCOMPLETE);
                    assertThat(r.passed()).isFalse();
                    assertThat(r.sectionRank()).isNull();
                    assertThat(r.percentage()).isEqualTo("99.00");
                });
    }

    @Test
    @DisplayName("entering the missing marks ranks the student and gives a Pass or a Fail")
    void enteringTheMissingPaper() {
        ExamResponse unitTest = exam("Unit Test");
        ExamScheduleResponse m = paper(unitTest, grade5, maths, EXAM_START, null, null, null);
        ExamScheduleResponse sc = paper(unitTest, grade5, science, EXAM_START, null, null, null);
        save(m, mark(asha, "60"), mark(ravi, "70"), mark(kiran, "99"));
        save(sc, mark(asha, "60"), mark(ravi, "70"), new MarkEntry(kiran.id(), null, true, null));

        // The missing paper is sat later and entered: 95 -- a pass, and first.
        save(sc, mark(kiran, "95"));
        var passed = as(() -> resultsService.studentResult(unitTest.id(), kiran.id()));
        assertThat(passed.outcome()).isEqualTo(ResultOutcome.PASS);
        assertThat(passed.passed()).isTrue();
        assertThat(passed.sectionRank()).isEqualTo(1);
        assertThat(as(() -> resultsService.studentResult(unitTest.id(), ravi.id())).sectionRank()).isEqualTo(2);

        // Had it been 20 (below the pass mark of 40): ranked, and a Fail.
        save(sc, mark(kiran, "20"));
        var failed = as(() -> resultsService.studentResult(unitTest.id(), kiran.id()));
        assertThat(failed.outcome()).isEqualTo(ResultOutcome.FAIL);
        assertThat(failed.sectionRank()).isNotNull();
    }

    @Test
    @DisplayName("position holders share a place on a tie")
    void tiedPositions() {
        ExamResponse unitTest = exam("Unit Test");
        ExamScheduleResponse p = paper(unitTest, grade5, maths, EXAM_START, null, null, null);
        save(p, mark(asha, "50"), mark(ravi, "50"), mark(kiran, "40"));
        as(() -> exams.publish(unitTest.id()));

        assertThat(as(() -> prints.tabulation(unitTest.id(), fiveA.id())).positionHolders())
                .extracting(ExamPrints.PositionHolder::position, ExamPrints.PositionHolder::name)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, "Asha Rao"),
                        org.assertj.core.groups.Tuple.tuple(1, "Ravi Rao"),
                        org.assertj.core.groups.Tuple.tuple(3, "Kiran Rao"));
    }

    @Test
    @DisplayName("unpublished results do not print")
    void unpublishedRefused() {
        ExamResponse draft = exam("Unit Test");
        ExamScheduleResponse p = paper(draft, grade5, maths, EXAM_START, null, null, null);
        save(p, mark(asha, "50"));

        assertThatThrownBy(() -> as(() -> prints.marksheets(draft.id(), fiveA.id(), null)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("not published");
        assertThatThrownBy(() -> as(() -> prints.tabulation(draft.id(), fiveA.id())))
                .isInstanceOf(BusinessRuleException.class);
        // The date sheet and admit cards are for before the exam, so a draft prints.
        assertThat(as(() -> prints.admitCards(draft.id(), null, fiveA.id())).cards()).hasSize(3);
    }

    @Test
    @DisplayName("a teacher prints marksheets but not admit cards; an accountant neither")
    void permissions() {
        signInAs(schoolId, "TEACHER");
        assertThat(as(() -> controller.marksheets(halfYearly.id(), fiveA.id(), null)).getBody().sheets()).hasSize(3);
        assertThatThrownBy(() -> as(() -> controller.admitCards(halfYearly.id(), null, fiveA.id())))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> as(() -> controller.updateSettings(new ExamPrints.Settings(true))))
                .isInstanceOf(AccessDeniedException.class);

        signInAs(schoolId, "ACCOUNTANT");
        assertThatThrownBy(() -> as(() -> controller.marksheets(halfYearly.id(), fiveA.id(), null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> as(() -> controller.timetable(halfYearly.id(), null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("another school cannot print this school's exam")
    void schoolsKeptApart() {
        Long other = newSchool("Other");
        signInAs(other, "SCHOOL_ADMIN");
        assertThatThrownBy(() -> in(other, () -> prints.timetable(halfYearly.id(), null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------------------------------------------------------------- fixtures

    private static ExamPrints.Marksheet sheet(ExamPrints.Marksheets sheets, StudentDetail who) {
        return sheets.sheets().stream().filter(s -> s.result().studentId().equals(who.id())).findFirst().orElseThrow();
    }

    private static int workingDaysMondayToSaturday(LocalDate from, LocalDate to) {
        int n = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            if (d.getDayOfWeek() != DayOfWeek.SUNDAY) {
                n++;
            }
        }
        return n;
    }

    private StudentDetail admit(String first, LocalDate admitted, String roll) {
        StudentDetail s = as(() -> students.admit(new StudentRequest(
                first, "Rao", LocalDate.of(2015, 1, 1), Gender.OTHER, admitted, null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));
        as(() -> enrollments.enrol(new EnrollmentRequest(s.id(), fiveA.id(), roll, null)));
        return s;
    }

    private ExamResponse exam(String name) {
        return as(() -> exams.create(new ExamRequest(name, ExamType.MIDTERM, new BigDecimal("100.00"), EXAM_START, EXAM_END)));
    }

    private ExamScheduleResponse paper(ExamResponse exam, ClassResponse cls, SubjectResponse subject, LocalDate on,
                                       LocalTime start, LocalTime end, String room) {
        return as(() -> exams.addSchedule(exam.id(), new ExamScheduleRequest(
                cls.id(), subject.id(), on, start, end, new BigDecimal("100.00"), new BigDecimal("40.00"), room)));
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

    private void band(String grade, String min, String max, boolean passing) {
        as(() -> grading.create(new GradeBandRequest(grade, new BigDecimal(min), new BigDecimal(max), null, null, passing)));
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "EP" + u, "ep" + u, premium)).getId();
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
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
