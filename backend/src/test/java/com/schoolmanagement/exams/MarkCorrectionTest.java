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
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.Notification;
import com.schoolmanagement.communication.NotificationRepository;
import com.schoolmanagement.communication.NotificationType;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.GradeBandRequest;
import com.schoolmanagement.exams.dto.MarkCorrectionDtos;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.portal.account.PortalAccountService;
import com.schoolmanagement.portal.account.dto.CreateParentAccountRequest;
import com.schoolmanagement.portal.account.dto.CreateStudentAccountRequest;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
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
 * Correcting a mark on a published exam.
 *
 * <p>Grade 5 A sits Mathematics and Science in the Half-Yearly, which is then
 * published. Ravi 90 and 80 (85%), Asha 90 and 70 (80%), Kiran absent from
 * Mathematics and 50 in Science (Incomplete), Mira nothing entered (no marks).
 * Kiran's mother and Kiran himself have portal logins; Asha's mother does too.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Mark corrections on a published exam")
class MarkCorrectionTest {

    private static final LocalDate EXAM_START = LocalDate.of(2026, 9, 1);
    private static final String REASON = "Answer script found after re-check";

    @Autowired private MarkCorrectionService corrections;
    @Autowired private ResultController controller;
    @Autowired private ResultService results;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;
    @Autowired private GradingService grading;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private PortalAccountService portalAccounts;
    @Autowired private NotificationRepository notifications;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbc;

    private Long schoolId;
    private Long adminId;
    private SectionResponse fiveA;
    private ExamResponse halfYearly;
    private ExamScheduleResponse mathsPaper;
    private ExamScheduleResponse sciencePaper;
    private StudentDetail ravi;
    private StudentDetail asha;
    private StudentDetail kiran;
    private StudentDetail mira;
    private Long kiranMotherUser;
    private Long kiranUser;
    private Long ashaMotherUser;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Fix");
        adminId = signInAs(schoolId, "SCHOOL_ADMIN");
        as(() -> sessionRepository.save(new AcademicSession("2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
        ClassResponse grade5 = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        fiveA = as(() -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
        SubjectResponse maths = as(() -> academics.createSubject(new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
        SubjectResponse science = as(() -> academics.createSubject(new SubjectRequest("Science", "SCI", SubjectType.CORE)));
        for (SubjectResponse s : List.of(maths, science)) {
            as(() -> academics.addSubjectToClass(grade5.id(), new ClassSubjectRequest(s.id(), 100, 40, false)));
        }
        band("A", "80.00", "100.00");
        band("C", "40.00", "79.99");

        ravi = admit("Ravi", "1", "+919845000501");
        asha = admit("Asha", "2", "+919845000502");
        kiran = admit("Kiran", "3", "+919845000503");
        mira = admit("Mira", "4", "+919845000504");

        halfYearly = as(() -> exams.create(new ExamRequest("Half-Yearly", ExamType.MIDTERM, new BigDecimal("100.00"),
                EXAM_START, LocalDate.of(2026, 9, 10))));
        mathsPaper = paper(grade5, maths);
        sciencePaper = paper(grade5, science);
        save(mathsPaper, mark(ravi, "90"), mark(asha, "90"), new MarkEntry(kiran.id(), null, true, "Fever"));
        save(sciencePaper, mark(ravi, "80"), mark(asha, "70"), mark(kiran, "50"));

        kiranMotherUser = parentLogin(kiran, "kiran.mother");
        kiranUser = as(() -> userIdOf(portalAccounts.createStudentAccount(kiran.id(),
                new CreateStudentAccountRequest(email("kiran"), "Student-Pass-2026")).email()));
        ashaMotherUser = parentLogin(asha, "asha.mother");

        as(() -> exams.publish(halfYearly.id()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // ----------------------------------------------------------------- tests

    @Test
    @DisplayName("completing an Absent paper: Incomplete becomes a Pass, ranked, and the others move as marks say")
    void completeAnAbsentPaper() {
        assertThat(result(kiran).outcome()).isEqualTo(ResultOutcome.INCOMPLETE);

        MarkCorrectionDtos.Outcome done = correct(mathsPaper, kiran, "95", REASON);

        // 95 + 50 = 145/200 = 72.50%: a Pass, third behind Ravi and Asha.
        assertThat(done.result().outcome()).isEqualTo(ResultOutcome.PASS);
        assertThat(done.result().percentage()).isEqualTo("72.50");
        assertThat(done.result().sectionRank()).isEqualTo(3);
        assertThat(result(ravi).sectionRank()).isEqualTo(1);
        assertThat(done.correction().oldValue()).isEqualTo("Absent");
        assertThat(done.correction().newMarks()).isEqualTo("95.00");
        assertThat(done.correction().correctedBy()).isEqualTo("Exam Office");
    }

    @Test
    @DisplayName("correcting an entered mark changes the total, the grade and the positions")
    void correctAMark() {
        // Asha 90 -> 100 in Mathematics: 170/200 = 85%, level with Ravi.
        MarkCorrectionDtos.Outcome done = correct(mathsPaper, asha, "100", "Totalling error on page 3");

        assertThat(done.correction().oldValue()).isEqualTo("90.00");
        assertThat(done.result().percentage()).isEqualTo("85.00");
        assertThat(done.result().grade()).isEqualTo("A");
        assertThat(done.result().sectionRank()).isEqualTo(1);
        assertThat(result(ravi).sectionRank()).isEqualTo(1);
    }

    @Test
    @DisplayName("completing a paper that was never entered records it as 'Not entered'")
    void completeAPaperNeverEntered() {
        assertThat(result(mira).outcome()).isEqualTo(ResultOutcome.NO_MARKS);

        MarkCorrectionDtos.Outcome done = correct(mathsPaper, mira, "60", "Mark was never typed in");
        assertThat(done.correction().oldValue()).isEqualTo("Not entered");
        assertThat(done.result().totalMarks()).isEqualTo("60.00");
    }

    @Test
    @DisplayName("refused: no reason, a mark above the maximum, the same mark, an unpublished exam")
    void refusals() {
        assertThatThrownBy(() -> correct(mathsPaper, kiran, "95", "too short"))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("reason");
        assertThatThrownBy(() -> correct(mathsPaper, kiran, "101", REASON))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("outside 0-100");
        assertThatThrownBy(() -> correct(mathsPaper, ravi, "90", REASON))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("nothing to correct");

        ExamResponse draft = as(() -> exams.create(new ExamRequest("Unit Test", ExamType.TEST, new BigDecimal("50.00"),
                EXAM_START, EXAM_START)));
        ExamScheduleResponse draftPaper = as(() -> exams.addSchedule(draft.id(), new ExamScheduleRequest(
                mathsPaper.classId(), mathsPaper.subjectId(), EXAM_START, null, null,
                new BigDecimal("50.00"), new BigDecimal("20.00"), null)));
        assertThatThrownBy(() -> correct(draftPaper, ravi, "30", REASON))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("not published");
    }

    @Test
    @DisplayName("everything else stays read-only: normal marks entry is still refused after publishing")
    void marksEntryStillRefused() {
        assertThatThrownBy(() -> save(mathsPaper, mark(kiran, "95")))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("no longer be changed");
    }

    @Test
    @DisplayName("the record is kept, and the application cannot change or delete it")
    void appendOnly() {
        correct(mathsPaper, kiran, "95", REASON);

        List<MarkCorrectionDtos.Entry> history = as(() -> corrections.history(halfYearly.id()));
        assertThat(history).singleElement().satisfies(e -> {
            assertThat(e.studentName()).isEqualTo("Kiran Rao");
            assertThat(e.subjectName()).isEqualTo("Mathematics");
            assertThat(e.reason()).isEqualTo(REASON);
        });

        assertThatThrownBy(() -> as(() -> jdbc.update("UPDATE mark_corrections SET reason = 'Rewritten afterwards'")))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> as(() -> jdbc.update("DELETE FROM mark_corrections")))
                .isInstanceOf(DataAccessException.class);
        assertThat(as(() -> corrections.history(halfYearly.id()))).hasSize(1);
    }

    @Test
    @DisplayName("the family told at publication is told the result changed -- and nobody else")
    void notifiesTheSameFamily() {
        long kiranMotherBefore = count(kiranMotherUser, NotificationType.RESULT_PUBLISHED);
        assertThat(kiranMotherBefore).isEqualTo(1);
        assertThat(count(kiranUser, NotificationType.RESULT_PUBLISHED)).isEqualTo(1);

        correct(mathsPaper, kiran, "95", REASON);

        assertThat(count(kiranMotherUser, NotificationType.RESULT_CORRECTED)).isEqualTo(1);
        assertThat(count(kiranUser, NotificationType.RESULT_CORRECTED)).isEqualTo(1);
        assertThat(count(ashaMotherUser, NotificationType.RESULT_CORRECTED)).isZero();
        Notification sent = as(() -> notifications.findInbox(kiranMotherUser, PageRequest.of(0, 10)).getContent())
                .stream().filter(n -> n.getType() == NotificationType.RESULT_CORRECTED).findFirst().orElseThrow();
        assertThat(sent.getTitle()).isEqualTo("Result updated: Half-Yearly");
        assertThat(sent.getBody()).contains("Mathematics").doesNotContain("95");
    }

    @Test
    @DisplayName("an admin cannot correct the mark of a child they are a parent of")
    void notYourOwnChild() {
        // The admin's own login is linked to Kiran's father.
        as(() -> {
            StudentDetail withFather = students.addGuardian(kiran.id(), new GuardianRequest("Mohan", "Rao", "+919845000599",
                    null, null, null, null, Relationship.FATHER, false, false, false, null));
            UUID father = withFather.guardians().stream().filter(g -> g.firstName().equals("Mohan")).findFirst().orElseThrow().id();
            String adminEmail = userRepository.findById(adminId).orElseThrow().getEmail();
            return portalAccounts.createParentAccount(father, new CreateParentAccountRequest(adminEmail, null, true));
        });
        signInExisting(schoolId, adminId);

        assertThatThrownBy(() -> correct(mathsPaper, kiran, "95", REASON))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("your own child");
        // Another child is fine.
        assertThat(correct(sciencePaper, asha, "75", REASON).result().totalMarks()).isEqualTo("165.00");
    }

    @Test
    @DisplayName("only a school admin may correct: a teacher and an accountant are refused")
    void permissions() {
        MarkCorrectionDtos.Request request = new MarkCorrectionDtos.Request(mathsPaper.id(), kiran.id(), new BigDecimal("95"), REASON);
        for (String role : List.of("TEACHER", "ACCOUNTANT")) {
            signInAs(schoolId, role);
            assertThatThrownBy(() -> as(() -> controller.correct(request))).isInstanceOf(AccessDeniedException.class);
        }
    }

    @Test
    @DisplayName("another school cannot reach this exam's papers")
    void schoolsKeptApart() {
        Long other = newSchool("Other");
        signInAs(other, "SCHOOL_ADMIN");
        assertThatThrownBy(() -> in(other, () -> corrections.correct(
                new MarkCorrectionDtos.Request(mathsPaper.id(), kiran.id(), new BigDecimal("95"), REASON))))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------------------------------------------------------------- fixtures

    private MarkCorrectionDtos.Outcome correct(ExamScheduleResponse paper, StudentDetail who, String marks, String reason) {
        return as(() -> corrections.correct(new MarkCorrectionDtos.Request(paper.id(), who.id(), new BigDecimal(marks), reason)));
    }

    private StudentResultResponse result(StudentDetail who) {
        return as(() -> results.studentResult(halfYearly.id(), who.id()));
    }

    private long count(Long userId, NotificationType type) {
        return as(() -> notifications.findInbox(userId, PageRequest.of(0, 50)).getContent())
                .stream().filter(n -> n.getType() == type).count();
    }

    private Long parentLogin(StudentDetail child, String local) {
        UUID guardian = child.guardians().getFirst().id();
        Long user = as(() -> userIdOf(portalAccounts.createParentAccount(guardian,
                new CreateParentAccountRequest(email(local), "Parent-Pass-2026", false)).email()));
        as(() -> portalAccounts.setPortalAccess(child.id(), guardian, true));
        return user;
    }

    private Long userIdOf(String email) {
        return userRepository.findByEmailAndSchoolId(email, schoolId).orElseThrow().getId();
    }

    private static String email(String local) {
        return local + "+" + UUID.randomUUID().toString().substring(0, 8) + "@home.test";
    }

    private StudentDetail admit(String first, String roll, String phone) {
        StudentDetail s = as(() -> students.admit(new StudentRequest(
                first, "Rao", LocalDate.of(2015, 1, 1), Gender.OTHER, LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null,
                List.of(new GuardianRequest("Lata", first, phone, null, null, null, null, Relationship.MOTHER, true, false, false, null)),
                null, null)));
        as(() -> enrollments.enrol(new EnrollmentRequest(s.id(), fiveA.id(), roll, null)));
        return s;
    }

    private ExamScheduleResponse paper(ClassResponse cls, SubjectResponse subject) {
        return as(() -> exams.addSchedule(halfYearly.id(), new ExamScheduleRequest(
                cls.id(), subject.id(), EXAM_START, null, null, new BigDecimal("100.00"), new BigDecimal("40.00"), null)));
    }

    private void save(ExamScheduleResponse paper, MarkEntry... entries) {
        as(() -> marks.save(new SaveMarksRequest(paper.id(), List.of(entries)), fiveA.id()));
    }

    private static MarkEntry mark(StudentDetail who, String score) {
        return new MarkEntry(who.id(), new BigDecimal(score), false, null);
    }

    private void band(String grade, String min, String max) {
        as(() -> grading.create(new GradeBandRequest(grade, new BigDecimal(min), new BigDecimal(max), null, null, true)));
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "MC" + u, "mc" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private Long signInAs(Long school, String roleCode) {
        Long userId = in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Exam", "Office");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        signInExisting(school, userId);
        return userId;
    }

    private void signInExisting(Long school, Long userId) {
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
