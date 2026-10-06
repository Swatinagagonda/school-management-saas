package com.schoolmanagement.portal;

import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.dto.AttendanceRosterEntry;
import com.schoolmanagement.attendance.dto.AttendanceRosterResponse;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceResponse;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.exams.ExamService;
import com.schoolmanagement.exams.ExamType;
import com.schoolmanagement.exams.MarksService;
import com.schoolmanagement.exams.ResultService;
import com.schoolmanagement.exams.dto.ClassResultResponse;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.MarksSheetResponse;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.exams.dto.SaveMarksResponse;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.finance.InvoiceService;
import com.schoolmanagement.finance.InvoiceStatus;
import com.schoolmanagement.finance.LateFeeMode;
import com.schoolmanagement.finance.LateFeeService;
import com.schoolmanagement.finance.dto.FeeSettingsRequest;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.iam.auth.AuthService;
import com.schoolmanagement.iam.auth.dto.LoginRequest;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.exams.print.CombinedResultService;
import com.schoolmanagement.exams.print.ExamPrintService;
import com.schoolmanagement.exams.print.ExamPrints;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.portal.dto.PortalExam;
import com.schoolmanagement.portal.dto.PortalProfile;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The firm rule: an overdue or unpaid fee never blocks anything outside the
 * finance screens.
 *
 * <p>Cyrus has an unpaid April invoice and Ayesha a part-paid one. A late-fee
 * rule is switched on and the overdue run is made, so both owe money past its
 * due date with a fine on top. Then each thing a school does with a student
 * is done for them -- attendance, marks, results, the exam printouts (date
 * sheet, admit card, marksheet, tabulation sheet, combined result card) and
 * both portal logins --
 * and each must behave exactly as it would for a child whose fees are paid.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Fee status never blocks the rest of the app")
class FeeStatusNeverBlocksTest {

    /** A Tuesday after the world's own register day, so nothing is marked yet. */
    private static final LocalDate TUESDAY = LocalDate.of(2026, 4, 7);

    @Autowired private ApplicationContext context;
    @Autowired private InvoiceService invoices;
    @Autowired private LateFeeService lateFees;
    @Autowired private AttendanceService attendance;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;
    @Autowired private ResultService results;
    @Autowired private ExamPrintService examPrints;
    @Autowired private CombinedResultService combinedResults;
    @Autowired private PortalService portal;
    @Autowired private AuthService auth;
    @Autowired private UserRepository users;
    @Autowired private TransactionTemplate tx;

    private PortalWorld world;

    @BeforeAll
    void makeFeesOverdue() {
        world = new PortalWorld(context);
        world.fixture.as(world.school, () -> lateFees.updateSettings(new FeeSettingsRequest(
                LateFeeMode.FIXED, new BigDecimal("100.00"), 0, null,
                null, null, null, null, null, null, null)));
        world.fixture.as(world.school, () -> invoices.refreshOverdueStatuses());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private InvoiceSummary aprilInvoice(UUID studentId) {
        return world.fixture.as(world.school, () -> invoices.forStudent(studentId)).getFirst();
    }

    @Test
    @DisplayName("the setup really leaves both children owing a fined, past-due fee")
    void feesAreOverdue() {
        InvoiceSummary cyrus = aprilInvoice(world.cyrus.uuid());
        assertThat(cyrus.status()).isEqualTo(InvoiceStatus.OVERDUE);
        assertThat(cyrus.fineAmount()).isEqualTo("100.00");
        assertThat(cyrus.balanceAmount()).isEqualTo("5100.00");

        InvoiceSummary ayesha = aprilInvoice(world.ayesha.uuid());
        assertThat(ayesha.fineAmount()).isEqualTo("100.00");
        assertThat(new BigDecimal(ayesha.balanceAmount())).isPositive();
        assertThat(ayesha.dueDate()).isBefore(LocalDate.now());
    }

    @Test
    @DisplayName("attendance: an overdue child is on the register and can be marked")
    void attendance() {
        AttendanceRosterResponse roster = world.fixture.as(world.school,
                () -> attendance.roster(world.school.sectionA().id(), TUESDAY));
        assertThat(roster.markable()).isTrue();
        assertThat(roster.students()).extracting(AttendanceRosterEntry::studentId)
                .contains(world.cyrus.uuid(), world.ayesha.uuid());

        MarkAttendanceResponse marked = world.fixture.as(world.school, () -> attendance.mark(
                new MarkAttendanceRequest(world.school.sectionA().id(), TUESDAY, List.of(
                        new StudentAttendanceEntry(world.cyrus.uuid(), AttendanceStatus.PRESENT, null),
                        new StudentAttendanceEntry(world.ayesha.uuid(), AttendanceStatus.PRESENT, null)),
                        false)));
        assertThat(marked.present()).isEqualTo(2);
    }

    @Test
    @DisplayName("marks: an overdue child is on the marks sheet and marks can be saved")
    void marksEntry() {
        UUID mathsId = world.fixture.as(world.school, () -> exams.schedules(world.midterm))
                .getFirst().subjectId();
        ExamResponse unitTest = world.fixture.as(world.school, () -> exams.create(new ExamRequest(
                "Unit Test " + UUID.randomUUID().toString().substring(0, 4), ExamType.TEST,
                new BigDecimal("50.00"), LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 2))));
        ExamScheduleResponse paper = world.fixture.as(world.school, () -> exams.addSchedule(unitTest.id(),
                new ExamScheduleRequest(world.school.grade().id(), mathsId, LocalDate.of(2026, 9, 1),
                        null, null, new BigDecimal("50.00"), new BigDecimal("20.00"), null)));

        MarksSheetResponse sheet = world.fixture.as(world.school,
                () -> marks.marksSheet(paper.id(), world.school.sectionA().id()));
        assertThat(sheet.editable()).isTrue();
        assertThat(sheet.students()).extracting(row -> row.studentId()).contains(world.cyrus.uuid());

        SaveMarksResponse saved = world.fixture.as(world.school, () -> marks.save(
                new SaveMarksRequest(paper.id(), List.of(
                        new MarkEntry(world.cyrus.uuid(), new BigDecimal("41"), false, null))),
                world.school.sectionA().id()));
        assertThat(saved.created()).isEqualTo(1);
    }

    @Test
    @DisplayName("results: an overdue child's result is computed and shown to staff")
    void results() {
        ClassResultResponse classResult = world.fixture.as(world.school,
                () -> results.classResults(world.midterm, world.school.sectionA().id()));
        assertThat(classResult.results()).extracting(StudentResultResponse::studentId)
                .contains(world.cyrus.uuid());

        StudentResultResponse cyrus = world.fixture.as(world.school,
                () -> results.studentResult(world.midterm, world.cyrus.uuid()));
        assertThat(cyrus.totalMarks()).isEqualTo("55.00");
        assertThat(cyrus.published()).isTrue();
    }

    @Test
    @DisplayName("exam printouts: the date sheet, an admit card, a marksheet and the tabulation sheet are never withheld")
    void examPrintouts() {
        ExamPrints.Timetable timetable = world.fixture.as(world.school, () -> examPrints.timetable(world.midterm, null));
        assertThat(timetable.classes()).isNotEmpty();

        ExamPrints.AdmitCards cards = world.fixture.as(world.school,
                () -> examPrints.admitCards(world.midterm, null, world.school.sectionA().id()));
        assertThat(cards.cards()).extracting(ExamPrints.AdmitCard::studentId)
                .contains(world.cyrus.uuid(), world.ayesha.uuid());

        ExamPrints.Marksheets sheet = world.fixture.as(world.school,
                () -> examPrints.marksheets(world.midterm, world.school.sectionA().id(), world.cyrus.uuid()));
        assertThat(sheet.sheets()).singleElement()
                .satisfies(s -> assertThat(s.result().totalMarks()).isEqualTo("55.00"));

        ExamPrints.Tabulation tabulation = world.fixture.as(world.school,
                () -> examPrints.tabulation(world.midterm, world.school.sectionA().id()));
        assertThat(tabulation.rows()).extracting(StudentResultResponse::studentId)
                .contains(world.cyrus.uuid(), world.ayesha.uuid());
    }

    @Test
    @DisplayName("the combined result card is never withheld: both overdue children get theirs, with their marks")
    void combinedResultCard() {
        ExamPrints.CombinedResult section = world.fixture.as(world.school,
                () -> combinedResults.combined(world.school.sectionA().id(), List.of(world.midterm), null));
        assertThat(section.cards()).extracting(ExamPrints.CombinedCard::studentId)
                .contains(world.cyrus.uuid(), world.ayesha.uuid());

        ExamPrints.CombinedResult cyrus = world.fixture.as(world.school,
                () -> combinedResults.combined(world.school.sectionA().id(), List.of(world.midterm), world.cyrus.uuid()));
        assertThat(cyrus.cards()).singleElement()
                .satisfies(c -> assertThat(c.totalObtained()).isNotEqualTo("0.00"));
    }

    @Test
    @DisplayName("parent portal: the father signs in and sees his overdue child's profile, attendance and results")
    void parentPortal() {
        LoginResponse login = auth.login(new LoginRequest(emailOf(world.fatherUser), PortalWorld.PASSWORD),
                "127.0.0.1", "test");
        assertThat(login.accessToken()).isNotBlank();

        PortalProfile child = world.as(world.school, world.fatherUser,
                () -> portal.child(world.cyrus.uuid()));
        assertThat(child.fullName()).startsWith("Cyrus");
        assertThat(world.as(world.school, world.fatherUser,
                () -> portal.childAttendance(world.cyrus.uuid(), LocalDate.of(2026, 4, 1),
                        LocalDate.of(2026, 4, 30))).presentDays()).isGreaterThanOrEqualTo(1);
        assertThat(world.as(world.school, world.fatherUser, () -> portal.childResults(world.cyrus.uuid())))
                .extracting(PortalExam::id).contains(world.midterm);
        assertThat(world.as(world.school, world.fatherUser,
                () -> portal.childResult(world.cyrus.uuid(), world.midterm)).totalMarks()).isEqualTo("55.00");
    }

    @Test
    @DisplayName("student portal: a child with a fee overdue still signs in and sees their own results")
    void studentPortal() {
        LoginResponse login = auth.login(new LoginRequest(emailOf(world.ayeshaUser), PortalWorld.PASSWORD),
                "127.0.0.1", "test");
        assertThat(login.accessToken()).isNotBlank();

        assertThat(world.as(world.school, world.ayeshaUser, () -> portal.me()).fullName())
                .startsWith("Ayesha");
        assertThat(world.as(world.school, world.ayeshaUser, () -> portal.myResult(world.midterm)).totalMarks())
                .isEqualTo("72.00");
    }

    private String emailOf(Long userId) {
        return TenantContext.runAs(world.school.id(), () -> tx.execute(s ->
                users.findById(userId).orElseThrow().getEmail()));
    }
}
