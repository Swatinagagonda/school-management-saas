package com.schoolmanagement.leave;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceRecordRepository;
import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.dto.AttendanceRosterEntry;
import com.schoolmanagement.attendance.dto.AttendanceSettingsRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.NotificationType;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.leave.dto.AskLeaveRequest;
import com.schoolmanagement.leave.dto.LeaveDetail;
import com.schoolmanagement.leave.dto.LeavePreview;
import com.schoolmanagement.leave.dto.LeavePreviewRequest;
import com.schoolmanagement.leave.dto.LeaveSummary;
import com.schoolmanagement.leave.dto.StudentLeaveBoard;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Student leave: a parent asks in the portal, the class teacher decides, and
 * the register shows the child as Excused. While the class teacher is away
 * or missing, the principal decides instead. Monday to Saturday school week.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Student leave")
class StudentLeaveTest {

    @Autowired private ApplicationContext context;
    @Autowired private StudentLeaveService leave;
    @Autowired private LeaveService staffLeave;
    @Autowired private AttendanceService attendance;
    @Autowired private AttendanceRecordRepository register;
    @Autowired private AcademicStructureService academics;
    @Autowired private StaffRepository staffRepository;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private TransactionTemplate tx;
    @Autowired private SchoolClock clock;

    private PortalFixture fixture;
    private SchoolRef school;
    private StudentRef asha;
    private StudentRef ravi;
    /** Asha's mother, with portal access to Asha only. */
    private Long mother;
    /** Sana, class teacher of Grade 5 A. */
    private Long sana;
    private Long principal;
    private LocalDate today;
    /** A Monday at least a week ahead. */
    private LocalDate monday;

    @BeforeEach
    void setUp() {
        fixture = new PortalFixture(context);
        school = fixture.school("StudentLeave");
        asha = fixture.enrolled(school, "Asha", school.sectionA());
        ravi = fixture.enrolled(school, "Ravi", school.sectionA());
        mother = parentOf(asha, "Mother");
        sana = fixture.teacher(school, "Sana");
        classTeacher(sana);
        principal = fixture.accountWithRoles(school, roles.findSystemRoleByCode("PRINCIPAL").orElseThrow());
        today = fixture.as(school, () -> clock.today());
        monday = today.plusWeeks(1).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================

    private Long parentOf(StudentRef child, String first) {
        GuardianRef guardian = fixture.guardianOf(school, child, first);
        Long user = fixture.parentAccount(school, guardian);
        fixture.grantPortalAccess(school, guardian.linkId());
        return user;
    }

    private Staff staffOf(Long userId) {
        return fixture.as(school, () -> staffRepository.findByUserId(userId).orElseThrow());
    }

    private void classTeacher(Long userId) {
        UUID staff = staffOf(userId).getUuid();
        fixture.as(school, () -> academics.updateSection(school.sectionA().id(), new SectionRequest("A", 40, staff)));
    }

    /** Runs as this account: its tenant, a transaction, its permissions. */
    private <T> T as(Long userId, Supplier<T> action) {
        UserPrincipal p = UserPrincipal.from(TenantContext.runAs(school.id(), () -> tx.execute(s ->
                users.findByIdWithRolesAndPermissions(userId).orElseThrow())));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()));
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }

    private LeaveDetail ask(LeaveType type, LocalDate from, LocalDate to) {
        return as(mother, () -> leave.ask(asha.uuid(), new AskLeaveRequest(type, from, to, false, "Fever, the doctor said rest")));
    }

    private List<LeaveSummary> waitingFor(Long userId) {
        return as(userId, () -> leave.board(null)).requests();
    }

    /** Two school days just gone: the later one, then the one before (skipping Sunday). */
    private LocalDate[] lastTwoSchoolDays() {
        LocalDate d1 = today.minusDays(1);
        if (d1.getDayOfWeek() == DayOfWeek.SUNDAY) d1 = d1.minusDays(1);
        LocalDate d2 = d1.minusDays(1);
        if (d2.getDayOfWeek() == DayOfWeek.SUNDAY) d2 = d2.minusDays(1);
        return new LocalDate[] {d1, d2};
    }

    private AttendanceStatus marked(StudentRef child, LocalDate day) {
        return fixture.as(school, () -> register.findForStudentsOn(List.of(child.id()), day).stream()
                .findFirst().map(r -> r.getStatus()).orElse(null));
    }

    // =====================================================================

    @Nested
    @DisplayName("A parent asks")
    class Asking {

        @Test
        @DisplayName("counts school days, skipping Sunday; tells the class teacher; not the reason in their list")
        void asks() {
            LeavePreview preview = as(mother, () -> leave.preview(asha.uuid(),
                    new LeavePreviewRequest(LeaveType.FAMILY, monday.minusDays(2), monday.plusDays(1), false)));
            assertThat(preview.days()).isEqualTo("3");
            assertThat(preview.skipped()).extracting(LeavePreview.SkippedDay::why).containsExactly("Sunday");

            LeaveDetail asked = ask(LeaveType.FAMILY, monday, monday.plusDays(1));
            assertThat(asked.summary().days()).isEqualTo("2");
            assertThat(asked.summary().designation()).isEqualTo(school.sectionA().displayName());
            assertThat(asked.summary().yours()).isTrue();

            assertThat(fixture.recipients(school, NotificationType.LEAVE)).containsExactly(sana);
            StudentLeaveBoard board = as(sana, () -> leave.board(null));
            assertThat(board.classTeacherOf()).containsExactly(school.sectionA().displayName());
            assertThat(board.requests()).extracting(LeaveSummary::name).containsExactly("Asha Pupil");
            assertThat(board.requests().getFirst().rerouted()).isFalse();
            // Not the principal's while the class teacher is here.
            assertThat(waitingFor(principal)).isEmpty();
        }

        @Test
        @DisplayName("refuses staff types, half days, muddled dates, too far back, and an overlap")
        void refusals() {
            assertThatThrownBy(() -> ask(LeaveType.CASUAL, monday, monday)).hasMessageContaining("for staff");
            assertThatThrownBy(() -> as(mother, () -> leave.ask(asha.uuid(), new AskLeaveRequest(
                    LeaveType.SICK, monday, monday, true, "x")))).hasMessageContaining("whole days");
            assertThatThrownBy(() -> ask(LeaveType.SICK, monday.plusDays(1), monday)).hasMessageContaining("cannot be before");
            assertThatThrownBy(() -> ask(LeaveType.FAMILY, today.minusDays(1), today.minusDays(1)))
                    .hasMessageContaining("only sick leave");
            assertThatThrownBy(() -> ask(LeaveType.SICK, today.minusDays(4), today.minusDays(4)))
                    .hasMessageContaining("up to 3 days back");

            ask(LeaveType.FAMILY, monday, monday.plusDays(2));
            assertThatThrownBy(() -> ask(LeaveType.SICK, monday.plusDays(2), monday.plusDays(3)))
                    .isInstanceOf(BusinessRuleException.class).hasMessageContaining("already has leave asked for");
        }

        @Test
        @DisplayName("only for their own child: another family's child is not found")
        void ownChildOnly() {
            assertThatThrownBy(() -> as(mother, () -> leave.ask(ravi.uuid(), new AskLeaveRequest(
                    LeaveType.SICK, monday, monday, false, "x")))).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("The class teacher decides")
    class Deciding {

        @Test
        @DisplayName("approving: a day already taken becomes Excused, a day they came stays, a later register shows Excused")
        void approve() {
            LocalDate[] days = lastTwoSchoolDays();
            LocalDate taken = days[0];
            LocalDate untaken = days[1];
            // The register for the later day was taken: Asha absent, Ravi present.
            fixture.as(school, () -> attendance.mark(new MarkAttendanceRequest(school.sectionA().id(), taken, List.of(
                    new StudentAttendanceEntry(asha.uuid(), AttendanceStatus.ABSENT, null),
                    new StudentAttendanceEntry(ravi.uuid(), AttendanceStatus.PRESENT, null)), false)));

            LeaveDetail asked = ask(LeaveType.SICK, untaken, taken);
            LeaveDetail done = as(sana, () -> leave.approve(asked.summary().id()));
            assertThat(done.summary().status()).isEqualTo(LeaveStatus.APPROVED);
            assertThat(done.decidedBy()).isEqualTo("Sana Teacher");

            assertThat(marked(asha, taken)).isEqualTo(AttendanceStatus.EXCUSED);
            assertThat(marked(ravi, taken)).isEqualTo(AttendanceStatus.PRESENT);
            // The earlier day was never taken: nothing written, and the register shows her Excused.
            assertThat(marked(asha, untaken)).isNull();
            List<AttendanceRosterEntry> roster = fixture.as(school, () ->
                    attendance.roster(school.sectionA().id(), untaken)).students();
            AttendanceRosterEntry ashaRow = roster.stream().filter(e -> e.studentId().equals(asha.uuid())).findFirst().orElseThrow();
            assertThat(ashaRow.status()).isEqualTo(AttendanceStatus.EXCUSED);
            assertThat(ashaRow.onLeave()).isTrue();
            assertThat(roster.stream().filter(e -> e.studentId().equals(ravi.uuid())).findFirst().orElseThrow().status()).isNull();

            assertThat(fixture.recipients(school, NotificationType.LEAVE)).contains(mother);
            assertThat(fixture.linkFor(school, mother, NotificationType.LEAVE)).isEqualTo("/portal/children/" + asha.uuid() + "/leave");
        }

        @Test
        @DisplayName("rejecting keeps the reason given, and tells the parent")
        void reject() {
            LeaveDetail asked = ask(LeaveType.FAMILY, monday, monday);
            LeaveDetail rejected = as(sana, () -> leave.reject(asked.summary().id(), "Unit test that day"));
            assertThat(rejected.decisionNote()).isEqualTo("Unit test that day");
            assertThat(as(mother, () -> leave.forChild(asha.uuid())).getFirst().decisionNote()).isEqualTo("Unit test that day");
        }

        @Test
        @DisplayName("another teacher cannot decide it, nor see it")
        void notTheirClass() {
            Long other = fixture.teacher(school, "Meera");
            LeaveDetail asked = ask(LeaveType.FAMILY, monday, monday);
            assertThat(waitingFor(other)).isEmpty();
            assertThatThrownBy(() -> as(other, () -> leave.approve(asked.summary().id())))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> as(other, () -> leave.get(asked.summary().id())))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("the clash: how many others in the class are already off on its busiest day")
        void clash() {
            Long raviMother = parentOf(ravi, "RaviMother");
            LeaveDetail his = as(raviMother, () -> leave.ask(ravi.uuid(), new AskLeaveRequest(
                    LeaveType.FAMILY, monday, monday, false, "Wedding")));
            as(sana, () -> leave.approve(his.summary().id()));

            ask(LeaveType.FAMILY, monday, monday.plusDays(1));
            assertThat(waitingFor(sana).getFirst().clash())
                    .isEqualTo(new LeaveSummary.Clash(monday, 1, false, school.sectionA().displayName()));
        }
    }

    @Nested
    @DisplayName("When the class teacher is away")
    class Rerouted {

        @Test
        @DisplayName("on approved leave today: the principal decides, until they are back")
        void classTeacherOnLeave() {
            // Her leave needs today to be a school day, so this test's own school works every day and the
            // test runs whichever day the suite does (it used to skip itself on Sundays).
            fixture.as(school, () -> context.getBean(AttendanceCalendarService.class).updateSettings(
                    new AttendanceSettingsRequest(EnumSet.allOf(DayOfWeek.class), new BigDecimal("75.00"), false, false)));
            // Sana's own sick leave for today, approved by the principal.
            LeaveDetail hers = as(sana, () -> staffLeave.ask(new AskLeaveRequest(
                    LeaveType.SICK, today, today, false, "Fever")));
            as(principal, () -> staffLeave.approve(hers.summary().id()));

            LeaveDetail asked = ask(LeaveType.FAMILY, monday, monday);
            assertThat(waitingFor(sana)).isEmpty();
            List<LeaveSummary> principals = waitingFor(principal);
            assertThat(principals).extracting(LeaveSummary::id).containsExactly(asked.summary().id());
            assertThat(principals.getFirst().rerouted()).isTrue();
            assertThat(fixture.recipients(school, NotificationType.LEAVE)).contains(principal);

            assertThat(as(principal, () -> leave.approve(asked.summary().id())).summary().status())
                    .isEqualTo(LeaveStatus.APPROVED);
        }

        @Test
        @DisplayName("no class teacher at all: the principal decides")
        void noClassTeacher() {
            fixture.as(school, () -> academics.updateSection(school.sectionA().id(), new SectionRequest("A", 40, null)));
            LeaveDetail asked = ask(LeaveType.FAMILY, monday, monday);
            assertThat(waitingFor(principal)).extracting(LeaveSummary::id).containsExactly(asked.summary().id());
        }

        @Test
        @DisplayName("no class teacher, a principal in the school: an admin with Approve leave does not decide it (owner, 2026-12-07, b)")
        void notTheAdmin() {
            fixture.as(school, () -> academics.updateSection(school.sectionA().id(), new SectionRequest("A", 40, null)));
            LeaveDetail asked = ask(LeaveType.FAMILY, monday, monday);
            Long admin = fixture.accountWithRoles(school, roles.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
            fixture.as(school, () -> {
                context.getBean(com.schoolmanagement.iam.access.AdminAccessService.class).grantEverything(admin);
                return null;
            });
            assertThat(waitingFor(admin)).isEmpty();
            assertThatThrownBy(() -> as(admin, () -> leave.approve(asked.summary().id())))
                    .isInstanceOf(com.schoolmanagement.common.error.ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Calling off")
    class CallingOff {

        @Test
        @DisplayName("withdrawn while waiting; approved and not begun, cancelled")
        void beforeItStarts() {
            LeaveDetail waiting = ask(LeaveType.FAMILY, monday, monday);
            assertThat(as(mother, () -> leave.cancel(asha.uuid(), waiting.summary().id())).summary().status())
                    .isEqualTo(LeaveStatus.CANCELLED);

            LeaveDetail approved = ask(LeaveType.FAMILY, monday, monday.plusDays(1));
            as(sana, () -> leave.approve(approved.summary().id()));
            assertThat(as(mother, () -> leave.cancel(asha.uuid(), approved.summary().id())).summary().status())
                    .isEqualTo(LeaveStatus.CANCELLED);
            // The register no longer shows her on leave.
            assertThat(fixture.as(school, () -> leave.onLeave(List.of(asha.id()), monday))).isEmpty();
        }

        @Test
        @DisplayName("under way: cut short at today; already taken: nothing left to call off")
        void underWay() {
            LocalDate yesterday = lastTwoSchoolDays()[0];
            LeaveDetail sick = ask(LeaveType.SICK, yesterday, today.plusDays(5));
            as(sana, () -> leave.approve(sick.summary().id()));

            LeaveDetail cut = as(mother, () -> leave.cancel(asha.uuid(), sick.summary().id()));
            assertThat(cut.summary().cutShortOn()).isEqualTo(today);
            assertThat(fixture.as(school, () -> leave.onLeave(List.of(asha.id()), today.plusDays(2)))).isEmpty();
            assertThat(fixture.as(school, () -> leave.onLeave(List.of(asha.id()), yesterday))).containsExactly(asha.id());

            assertThatThrownBy(() -> as(mother, () -> leave.cancel(asha.uuid(), sick.summary().id())))
                    .hasMessageContaining("already been taken");
        }
    }

    @Test
    @DisplayName("schools are kept apart")
    void schoolsApart() {
        LeaveDetail asked = ask(LeaveType.FAMILY, monday, monday);
        SchoolRef other = fixture.school("StudentLeaveElsewhere");
        Long theirTeacher = fixture.teacher(other, "Zoya");
        Long theirStaff = fixture.as(other, () -> staffRepository.findByUserId(theirTeacher).orElseThrow().getId());
        assertThat(theirStaff).isNotNull();
        UserPrincipal p = UserPrincipal.from(TenantContext.runAs(other.id(), () -> tx.execute(s ->
                users.findByIdWithRolesAndPermissions(theirTeacher).orElseThrow())));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()));
        assertThatThrownBy(() -> TenantContext.runAs(other.id(), () -> tx.execute(s -> leave.approve(asked.summary().id()))))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
