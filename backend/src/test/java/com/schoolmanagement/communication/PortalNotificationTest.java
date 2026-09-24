package com.schoolmanagement.communication;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.dto.AttendanceSettingsRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.communication.dto.NoticeRequest;
import com.schoolmanagement.communication.dto.NoticeResponse;
import com.schoolmanagement.exams.ExamService;
import com.schoolmanagement.exams.ExamType;
import com.schoolmanagement.exams.GradingService;
import com.schoolmanagement.exams.MarksService;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.GradeBandRequest;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
import com.schoolmanagement.finance.FeeFrequency;
import com.schoolmanagement.finance.FeeHeadType;
import com.schoolmanagement.finance.FeeSetupService;
import com.schoolmanagement.finance.InvoiceService;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeHeadResponse;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesResponse;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What each event and notice actually delivers once portal accounts exist
 * (portal phase P2).
 *
 * <p>Driven end to end through the real publishers -- the register, the
 * invoice run, exam publication, notice publication -- and read back from the
 * {@code notifications} table, so what is asserted is what a family would
 * find in their inbox. Each scenario also plants eligible families who must
 * NOT be told, because the defect this phase exists to prevent is not a
 * missing notification: it is one child's news reaching everybody.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Portal notifications")
class PortalNotificationTest {

    /** A Monday inside the fixture's session, after the fixture's enrolment date. */
    private static final LocalDate SCHOOL_DAY = LocalDate.of(2026, 4, 6);

    @Autowired private ApplicationContext context;
    @Autowired private AttendanceService attendance;
    @Autowired private AttendanceCalendarService calendar;
    @Autowired private FeeSetupService feeSetup;
    @Autowired private InvoiceService invoices;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;
    @Autowired private GradingService grading;
    @Autowired private NoticeService notices;
    @Autowired private AcademicStructureService academics;

    private PortalFixture fixture;
    private SchoolRef school;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Notify");
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private Long eligibleParentOf(SchoolRef in, StudentRef child, String name) {
        GuardianRef guardian = fixture.guardianOf(in, child, name);
        Long parent = fixture.parentAccount(in, guardian);
        fixture.grantPortalAccess(in, guardian.linkId());
        return parent;
    }

    // =====================================================================
    // Absence (ATT-8)
    // =====================================================================

    @Nested
    @DisplayName("Absence")
    class Absence {

        @BeforeEach
        void notifyOnAbsence() {
            // Off by default per school; a school opts in.
            fixture.as(school, () -> calendar.updateSettings(new AttendanceSettingsRequest(
                    EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY),
                    new BigDecimal("75.00"), true, false)));
        }

        private void mark(SchoolRef in, SectionResponse section, StudentRef student,
                          AttendanceStatus status) {
            fixture.as(in, () -> attendance.mark(new MarkAttendanceRequest(
                    section.id(), SCHOOL_DAY,
                    List.of(new StudentAttendanceEntry(student.uuid(), status, null)), false)));
        }

        @Test
        @DisplayName("reaches only the absent child's portal-enabled guardians")
        void onlyThatChildsFamily() {
            StudentRef ayesha = fixture.enrolled(school, "Ayesha", school.sectionA());
            Long ayeshasParent = eligibleParentOf(school, ayesha, "Sana");

            // Everyone who must NOT hear about Ayesha:
            GuardianRef lockedOut = fixture.guardianOf(school, ayesha, "Nida");
            Long guardianWithoutAccess = fixture.parentAccount(school, lockedOut);
            Long ayeshaHerself = fixture.studentAccount(school, ayesha);
            Long otherParent = eligibleParentOf(school,
                    fixture.enrolled(school, "Bilal", school.sectionA()), "Hina");
            Long teacher = fixture.teacher(school, "Maryam");

            mark(school, school.sectionA(), ayesha, AttendanceStatus.ABSENT);

            List<Long> told = fixture.recipients(school, NotificationType.ATTENDANCE_ABSENCE);
            assertThat(told).containsExactly(ayeshasParent);
            assertThat(told).doesNotContain(
                    guardianWithoutAccess, ayeshaHerself, otherParent, teacher);
        }

        @Test
        @DisplayName("links into the portal, to that child's attendance on that day")
        void linksToTheChildsAttendance() {
            StudentRef ayesha = fixture.enrolled(school, "Ayesha", school.sectionA());
            Long parent = eligibleParentOf(school, ayesha, "Sana");

            mark(school, school.sectionA(), ayesha, AttendanceStatus.ABSENT);

            assertThat(fixture.linkFor(school, parent, NotificationType.ATTENDANCE_ABSENCE))
                    .isEqualTo("/portal/children/" + ayesha.uuid() + "/attendance?date=2026-04-06");
        }

        @Test
        @DisplayName("a register that is rolled back tells nobody")
        void rollbackTellsNobody() {
            StudentRef ayesha = fixture.enrolled(school, "Ayesha", school.sectionA());
            eligibleParentOf(school, ayesha, "Sana");

            // AFTER_COMMIT: the event is published, the save is undone, and
            // nothing may reach the family -- you cannot un-tell somebody.
            fixture.runRolledBack(school, () -> attendance.mark(new MarkAttendanceRequest(
                    school.sectionA().id(), SCHOOL_DAY,
                    List.of(new StudentAttendanceEntry(ayesha.uuid(), AttendanceStatus.ABSENT, null)),
                    false)));

            assertThat(fixture.recipients(school, NotificationType.ATTENDANCE_ABSENCE)).isEmpty();
        }

        @Test
        @DisplayName("another school's families are never told")
        void crossTenant() {
            SchoolRef other = fixture.school("Other");
            Long theirParent = eligibleParentOf(other,
                    fixture.enrolled(other, "Zara", other.sectionA()), "Rabia");

            StudentRef ayesha = fixture.enrolled(school, "Ayesha", school.sectionA());
            Long ourParent = eligibleParentOf(school, ayesha, "Sana");
            mark(school, school.sectionA(), ayesha, AttendanceStatus.ABSENT);

            assertThat(fixture.recipients(school, NotificationType.ATTENDANCE_ABSENCE))
                    .containsExactly(ourParent);
            assertThat(fixture.recipients(other, NotificationType.ATTENDANCE_ABSENCE)).isEmpty();
            assertThat(fixture.recipients(school, NotificationType.ATTENDANCE_ABSENCE))
                    .doesNotContain(theirParent);
        }
    }

    // =====================================================================
    // Invoices
    // =====================================================================

    @Nested
    @DisplayName("Invoices")
    class Invoices {

        @BeforeEach
        void feeStructure() {
            FeeHeadResponse tuition = fixture.as(school, () -> feeSetup.createHead(
                    new FeeHeadRequest("Tuition", "TUITION", FeeHeadType.RECURRING,
                            new BigDecimal("5000.00"), false, 0)));
            fixture.as(school, () -> feeSetup.createStructure(new FeeStructureRequest(
                    "Grade 5 fees", school.grade().id(), null,
                    List.of(new FeeStructureItemRequest(tuition.id(), new BigDecimal("5000.00"),
                            FeeFrequency.MONTHLY, 10)))));
        }

        private GenerateInvoicesResponse run() {
            return fixture.as(school, () -> invoices.generate(
                    new GenerateInvoicesRequest("2026-04", LocalDate.of(2026, 4, 1), null, null)));
        }

        @Test
        @DisplayName("reaches the invoiced families' guardians, never the students")
        void reachesInvoicedFamilies() {
            StudentRef ayesha = fixture.enrolled(school, "Ayesha", school.sectionA());
            Long ayeshasParent = eligibleParentOf(school, ayesha, "Sana");
            Long ayeshaHerself = fixture.studentAccount(school, ayesha);
            StudentRef bilal = fixture.enrolled(school, "Bilal", school.sectionB());
            Long bilalsParent = eligibleParentOf(school, bilal, "Hina");

            assertThat(run().generated()).isEqualTo(2);

            List<Long> told = fixture.recipients(school, NotificationType.INVOICE_GENERATED);
            assertThat(told).containsExactlyInAnyOrder(ayeshasParent, bilalsParent);
            // Students do not see fees in this version (D1).
            assertThat(told).doesNotContain(ayeshaHerself);
            assertThat(fixture.linkFor(school, ayeshasParent, NotificationType.INVOICE_GENERATED))
                    .isEqualTo("/portal");
        }

        @Test
        @DisplayName("a re-run tells only the families it newly billed")
        void reRunTellsOnlyTheNewlyBilled() {
            Long earlyParent = eligibleParentOf(school,
                    fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");
            run();

            // A late enrolment, then the same month again (FEE-5): the second
            // run bills only the newcomer. Resolving by billing period would
            // re-tell every family billed in April about a run that billed one.
            Long lateParent = eligibleParentOf(school,
                    fixture.enrolled(school, "Bilal", school.sectionA()), "Hina");
            assertThat(run().generated()).isEqualTo(1);

            List<Long> told = fixture.recipients(school, NotificationType.INVOICE_GENERATED);
            assertThat(told).containsExactlyInAnyOrder(earlyParent, lateParent);
        }
    }

    // =====================================================================
    // Results (EXM-8)
    // =====================================================================

    @Nested
    @DisplayName("Results")
    class Results {

        @Test
        @DisplayName("reaches the families and students of the classes that sat the exam, only")
        void reachesTheClassesThatSatIt() {
            SubjectResponse maths = fixture.subjectInCurriculum(school, "Mathematics", "MATH");
            fixture.as(school, () -> grading.create(new GradeBandRequest(
                    "P", new BigDecimal("0.00"), new BigDecimal("100.00"), null, null, true)));

            StudentRef ayesha = fixture.enrolled(school, "Ayesha", school.sectionA());
            Long ayeshasParent = eligibleParentOf(school, ayesha, "Sana");
            Long ayeshaHerself = fixture.studentAccount(school, ayesha);
            // Same class, the other section: the class sat it.
            Long bilalsParent = eligibleParentOf(school,
                    fixture.enrolled(school, "Bilal", school.sectionB()), "Hina");

            // A different class, which did NOT sit it.
            ClassResponse grade6 = fixture.as(school, () -> academics.createClass(
                    new ClassRequest("Grade 6", 6, null)));
            SectionResponse grade6A = fixture.as(school, () -> academics.createSection(
                    grade6.id(), new SectionRequest("A", 40, null)));
            Long otherClassParent = eligibleParentOf(school,
                    fixture.enrolled(school, "Cyrus", grade6A), "Nida");

            ExamResponse midterm = fixture.as(school, () -> exams.create(new ExamRequest(
                    "Midterm", ExamType.MIDTERM, new BigDecimal("100.00"),
                    LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 10))));
            ExamScheduleResponse paper = fixture.as(school, () -> exams.addSchedule(midterm.id(),
                    new ExamScheduleRequest(school.grade().id(), maths.id(), LocalDate.of(2026, 9, 1),
                            null, null, new BigDecimal("100.00"), new BigDecimal("40.00"), null)));
            fixture.as(school, () -> marks.save(new SaveMarksRequest(paper.id(), List.of(
                    new MarkEntry(ayesha.uuid(), new BigDecimal("72"), false, null))),
                    school.sectionA().id()));

            fixture.as(school, () -> exams.publish(midterm.id()));

            List<Long> told = fixture.recipients(school, NotificationType.RESULT_PUBLISHED);
            assertThat(told).containsExactlyInAnyOrder(ayeshasParent, ayeshaHerself, bilalsParent);
            assertThat(told).doesNotContain(otherClassParent);
            assertThat(fixture.linkFor(school, ayeshaHerself, NotificationType.RESULT_PUBLISHED))
                    .isEqualTo("/portal");
        }
    }

    // =====================================================================
    // Notices
    // =====================================================================

    @Nested
    @DisplayName("Notices")
    class Notices {

        private NoticeResponse draft(NoticeAudience audience) {
            return fixture.as(school, () -> notices.create(new NoticeRequest(
                    "Sports day", "Details", audience, null, null, null, null, false)));
        }

        @Test
        @DisplayName("each recipient's link is one they can open: staff board or portal")
        void linksBySide() {
            Long teacher = fixture.teacher(school, "Maryam");
            Long parent = eligibleParentOf(school,
                    fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");

            NoticeResponse notice = draft(NoticeAudience.ALL);
            fixture.as(school, () -> notices.publish(notice.id()));

            // A portal-only account holds no notice:read; the staff board would
            // refuse the very person it was sent to.
            assertThat(fixture.linkFor(school, teacher, NotificationType.NOTICE)).isEqualTo("/notices");
            assertThat(fixture.linkFor(school, parent, NotificationType.NOTICE)).isEqualTo("/portal/notices");
        }

        @Test
        @DisplayName("a PARENTS notice never reaches staff")
        void parentsNoticeExcludesStaff() {
            Long teacher = fixture.teacher(school, "Maryam");
            Long parent = eligibleParentOf(school,
                    fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");

            NoticeResponse notice = draft(NoticeAudience.PARENTS);
            fixture.as(school, () -> notices.publish(notice.id()));

            assertThat(fixture.recipients(school, NotificationType.NOTICE)).containsExactly(parent);
            assertThat(fixture.recipients(school, NotificationType.NOTICE)).doesNotContain(teacher);
        }

        @Test
        @DisplayName("a draft reaches nobody, however eligible its audience")
        void draftTellsNobody() {
            eligibleParentOf(school, fixture.enrolled(school, "Ayesha", school.sectionA()), "Sana");
            fixture.teacher(school, "Maryam");

            draft(NoticeAudience.ALL);
            draft(NoticeAudience.PARENTS);

            assertThat(fixture.recipients(school, NotificationType.NOTICE)).isEmpty();
        }
    }
}
