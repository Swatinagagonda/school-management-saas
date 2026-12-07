package com.schoolmanagement.leave;

import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.HolidayType;
import com.schoolmanagement.attendance.dto.HolidayRequest;
import com.schoolmanagement.attendance.staff.AttendanceSource;
import com.schoolmanagement.attendance.staff.StaffAttendance;
import com.schoolmanagement.attendance.staff.StaffAttendanceRepository;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.NotificationRepository;
import com.schoolmanagement.communication.NotificationType;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.leave.dto.AskLeaveRequest;
import com.schoolmanagement.leave.dto.LeaveDetail;
import com.schoolmanagement.leave.dto.LeavePreview;
import com.schoolmanagement.leave.dto.LeavePreviewRequest;
import com.schoolmanagement.leave.dto.LeaveSummary;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Staff leave: a teacher asks, the principal decides, and approval marks the
 * days "Leave" in staff attendance. The school keeps the default week, Monday
 * to Saturday, so Sundays are skipped.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff leave")
class LeaveTest {

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private LeaveService leave;
    @Autowired private StaffService staffService;
    @Autowired private StaffRepository staffRepository;
    @Autowired private StaffAttendanceRepository attendance;
    @Autowired private AttendanceCalendarService calendar;
    @Autowired private NotificationRepository notifications;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JwtService jwtService;
    @Autowired private SchoolClock clock;
    @Autowired private MockMvc mvc;

    private Long schoolId;
    /** Kavitha, a teacher with a login: the one asking. */
    private Person kavitha;
    /** The principal, who decides. */
    private Long principal;
    private LocalDate today;
    /** A Monday at least a week ahead: Monday to Saturday are working days, Sunday is not. */
    private LocalDate monday;

    private record Person(Long userId, StaffDetail staff) {
    }

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Leave");
        kavitha = staffWithLogin("Kavitha", StaffType.TEACHING, "TEACHER");
        principal = user(schoolId, "PRINCIPAL", "Usha");
        today = in(schoolId, () -> clock.today());
        monday = today.plusWeeks(1).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "LV" + u, "lv" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Long userId, Supplier<T> action) {
        signIn(schoolId, userId);
        return in(schoolId, action);
    }

    private Long user(Long school, String roleCode, String firstName) {
        return in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), firstName, "Rao");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
    }

    /** A member of staff with a login of this role, linked to their staff record. */
    private Person staffWithLogin(String first, StaffType type, String roleCode) {
        Long userId = user(schoolId, roleCode, first);
        signIn(schoolId, user(schoolId, "SCHOOL_ADMIN", "Office"));
        StaffDetail staff = in(schoolId, () -> staffService.hire(new StaffRequest(
                first, "Rao", Gender.FEMALE, "+919000000001", type == StaffType.TEACHING ? "Teacher" : "Clerk", type,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20), null, null, null, null,
                null, null, 5, new BigDecimal("30000.00"), null)));
        in(schoolId, () -> {
            Staff record = staffRepository.findByUuid(staff.id()).orElseThrow();
            record.setUser(userRepository.findById(userId).orElseThrow());
            return staffRepository.save(record);
        });
        return new Person(userId, staff);
    }

    private void signIn(Long school, Long userId) {
        UserPrincipal p = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()));
    }

    private String token(Long userId) {
        User user = in(schoolId, () -> userRepository.findById(userId).orElseThrow());
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private LeaveDetail ask(Person who, LeaveType type, LocalDate from, LocalDate to) {
        return as(who.userId(), () -> leave.ask(new AskLeaveRequest(type, from, to, false, "Fever and a doctor's visit")));
    }

    private StaffAttendance day(Person who, LocalDate date) {
        return in(schoolId, () -> staffRepository.findByUuid(who.staff().id())
                .flatMap(s -> attendance.findByStaffIdAndAttendanceDate(s.getId(), date)).orElse(null));
    }

    private List<NotificationType> inbox(Long userId) {
        return in(schoolId, () -> notifications.findInbox(userId, PageRequest.of(0, 20)).stream()
                .map(n -> n.getType()).toList());
    }

    // =====================================================================

    @Nested
    @DisplayName("Asking")
    class Asking {

        @Test
        @DisplayName("counts working days: Sunday and a holiday are skipped, a half day is half")
        void counting() {
            in(schoolId, () -> calendar.createHoliday(new HolidayRequest(monday.plusDays(1), "Diwali", HolidayType.RELIGIOUS, null)));

            // Saturday to the next Wednesday: Sat, Mon, Wed are working; Sun is off, Tue is Diwali.
            LeavePreview preview = as(kavitha.userId(), () -> leave.preview(new LeavePreviewRequest(
                    LeaveType.CASUAL, monday.minusDays(2), monday.plusDays(2), false)));
            assertThat(preview.days()).isEqualTo("3");
            assertThat(preview.skipped()).extracting(LeavePreview.SkippedDay::why).containsExactly("Sunday", "Diwali");
            assertThat(preview.problem()).isNull();

            LeaveDetail half = as(kavitha.userId(), () -> leave.ask(new AskLeaveRequest(
                    LeaveType.PERSONAL, monday, monday, true, "Bank work")));
            assertThat(half.summary().days()).isEqualTo("0.5");
            assertThat(half.summary().status()).isEqualTo(LeaveStatus.REQUESTED);
            assertThat(half.reason()).isEqualTo("Bank work");
        }

        @Test
        @DisplayName("only sick leave may be asked for afterwards, and only up to 7 days back")
        void backdating() {
            LocalDate lastWeek = today.minusDays(3);
            assertThatThrownBy(() -> ask(kavitha, LeaveType.CASUAL, lastWeek, lastWeek))
                    .hasMessageContaining("only sick leave can be asked for afterwards");
            assertThatThrownBy(() -> ask(kavitha, LeaveType.SICK, today.minusDays(8), today.minusDays(8)))
                    .hasMessageContaining("up to 7 days back");

            LocalDate sickDay = today.minusDays(today.getDayOfWeek() == DayOfWeek.MONDAY ? 2 : 1);
            assertThat(ask(kavitha, LeaveType.SICK, sickDay, sickDay).summary().status()).isEqualTo(LeaveStatus.REQUESTED);
        }

        @Test
        @DisplayName("refuses muddled dates, a students' type, days that are all off, and an overlap")
        void refusals() {
            assertThatThrownBy(() -> ask(kavitha, LeaveType.CASUAL, monday.plusDays(1), monday))
                    .hasMessageContaining("cannot be before");
            assertThatThrownBy(() -> as(kavitha.userId(), () -> leave.ask(new AskLeaveRequest(
                    LeaveType.CASUAL, monday, monday.plusDays(1), true, "x")))).hasMessageContaining("single date");
            assertThatThrownBy(() -> ask(kavitha, LeaveType.FAMILY, monday, monday)).hasMessageContaining("for students");
            LocalDate sunday = monday.minusDays(1);
            assertThatThrownBy(() -> ask(kavitha, LeaveType.CASUAL, sunday, sunday)).hasMessageContaining("weekly offs or holidays");

            ask(kavitha, LeaveType.CASUAL, monday, monday.plusDays(2));
            assertThatThrownBy(() -> ask(kavitha, LeaveType.SICK, monday.plusDays(2), monday.plusDays(3)))
                    .hasMessageContaining("already have leave asked for on " );
        }

        @Test
        @DisplayName("needs a login linked to a staff record: an office login with none cannot ask")
        void noStaffRecord() {
            Long office = user(schoolId, "SCHOOL_ADMIN", "Office");
            assertThatThrownBy(() -> as(office, () -> leave.ask(new AskLeaveRequest(
                    LeaveType.CASUAL, monday, monday, false, "x")))).hasMessageContaining("not linked to a staff record");
        }
    }

    @Nested
    @DisplayName("Deciding")
    class Deciding {

        @Test
        @DisplayName("approving marks each working day Leave; a day they were at school stays; the register follows")
        void approve() {
            // The Monday is already marked absent by hand; the Wednesday shows them scanned in.
            in(schoolId, () -> {
                Staff staff = staffRepository.findByUuid(kavitha.staff().id()).orElseThrow();
                attendance.save(new StaffAttendance(staff, monday, StaffAttendanceStatus.ABSENT, AttendanceSource.MANUAL, null));
                return attendance.save(new StaffAttendance(staff, monday.plusDays(2), StaffAttendanceStatus.PRESENT, AttendanceSource.QR, null));
            });
            LeaveDetail asked = ask(kavitha, LeaveType.SICK, monday.minusDays(1), monday.plusDays(2));
            assertThat(asked.summary().days()).isEqualTo("3");

            LeaveDetail done = as(principal, () -> leave.approve(asked.summary().id()));
            assertThat(done.summary().status()).isEqualTo(LeaveStatus.APPROVED);
            assertThat(done.decidedBy()).isEqualTo("Usha Rao");

            assertThat(day(kavitha, monday.minusDays(1))).as("Sunday is not marked").isNull();
            for (LocalDate d : List.of(monday, monday.plusDays(1))) {
                assertThat(day(kavitha, d).getStatus()).isEqualTo(StaffAttendanceStatus.LEAVE);
                assertThat(day(kavitha, d).getSource()).isEqualTo(AttendanceSource.LEAVE);
                assertThat(day(kavitha, d).getRemarks()).isEqualTo("Approved leave (Sick)").doesNotContain("Fever");
            }
            assertThat(day(kavitha, monday.plusDays(2)).getStatus()).isEqualTo(StaffAttendanceStatus.PRESENT);

            assertThatThrownBy(() -> as(principal, () -> leave.reject(asked.summary().id(), "Late")))
                    .hasMessageContaining("already approved");
        }

        @Test
        @DisplayName("rejecting keeps the reason given; it needs one")
        void reject() throws Exception {
            LeaveDetail asked = ask(kavitha, LeaveType.CASUAL, monday, monday);
            mvc.perform(post("/api/v1/leave/requests/{id}/reject", asked.summary().id())
                            .header("Authorization", token(principal))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"  \"}"))
                    .andExpect(status().isBadRequest());

            LeaveDetail rejected = as(principal, () -> leave.reject(asked.summary().id(), "Exams that week"));
            assertThat(rejected.summary().status()).isEqualTo(LeaveStatus.REJECTED);
            assertThat(rejected.decisionNote()).isEqualTo("Exams that week");
            assertThat(day(kavitha, monday)).isNull();
        }

        @Test
        @DisplayName("nobody decides on their own leave: the principal's own request goes to someone else")
        void ownLeave() {
            Person usha = staffWithLogin("Usha", StaffType.TEACHING, "PRINCIPAL");
            LeaveDetail asked = ask(usha, LeaveType.PERSONAL, monday, monday);
            assertThat(as(usha.userId(), () -> leave.list(null)))
                    .filteredOn(LeaveSummary::yours).extracting(LeaveSummary::id).containsExactly(asked.summary().id());
            assertThatThrownBy(() -> as(usha.userId(), () -> leave.approve(asked.summary().id())))
                    .hasMessageContaining("your own leave");
            assertThat(as(principal, () -> leave.approve(asked.summary().id())).summary().status())
                    .isEqualTo(LeaveStatus.APPROVED);
        }

        @Test
        @DisplayName("each waiting row says how many other teachers are already off on its busiest day")
        void clash() {
            Person anita = staffWithLogin("Anita", StaffType.TEACHING, "TEACHER");
            Person ravi = staffWithLogin("Ravi", StaffType.TEACHING, "TEACHER");
            Person farida = staffWithLogin("Farida", StaffType.NON_TEACHING, "OFFICE_CLERK");
            for (Person p : List.of(anita, ravi, farida)) {
                LeaveDetail d = ask(p, LeaveType.CASUAL, monday, monday);
                as(principal, () -> leave.approve(d.summary().id()));
            }
            LeaveDetail ravisTuesday = ask(ravi, LeaveType.CASUAL, monday.plusDays(1), monday.plusDays(1));
            as(principal, () -> leave.approve(ravisTuesday.summary().id()));

            ask(kavitha, LeaveType.CASUAL, monday, monday.plusDays(1));
            LeaveSummary row = as(principal, () -> leave.list(null)).getFirst();
            // Monday: Anita and Ravi (Farida is office staff, so not counted for a teacher).
            assertThat(row.clash()).isEqualTo(new LeaveSummary.Clash(monday, 2, true, null));
        }

        @Test
        @DisplayName("tells the principal when asked, and the teacher when decided")
        void notifications() {
            LeaveDetail asked = ask(kavitha, LeaveType.CASUAL, monday, monday);
            assertThat(inbox(principal)).contains(NotificationType.LEAVE);
            assertThat(inbox(kavitha.userId())).doesNotContain(NotificationType.LEAVE);

            as(principal, () -> leave.approve(asked.summary().id()));
            assertThat(inbox(kavitha.userId())).containsExactly(NotificationType.LEAVE);
        }
    }

    @Nested
    @DisplayName("The only head")
    class OnlyHead {

        @Test
        @DisplayName("nobody else could approve it: their own leave is recorded straight away, marked as such")
        void recordedDirectly() {
            // A school whose one administrator is also on the staff, with no principal.
            schoolId = newSchool("OneHead");
            Long head = user(schoolId, "SCHOOL_ADMIN", "Meena");
            signIn(schoolId, head);
            StaffDetail staff = in(schoolId, () -> staffService.hire(new StaffRequest(
                    "Meena", "Rao", Gender.FEMALE, "+919000000009", "Head", StaffType.TEACHING,
                    LocalDate.of(2020, 4, 1), LocalDate.of(1980, 5, 20), null, null, null, null,
                    null, null, 20, new BigDecimal("60000.00"), null)));
            in(schoolId, () -> {
                Staff record = staffRepository.findByUuid(staff.id()).orElseThrow();
                record.setUser(userRepository.findById(head).orElseThrow());
                return staffRepository.save(record);
            });
            Person meena = new Person(head, staff);

            assertThat(as(head, () -> leave.preview(new LeavePreviewRequest(LeaveType.CASUAL, monday, monday, false)))
                    .recordedDirectly()).isTrue();
            LeaveDetail recorded = ask(meena, LeaveType.CASUAL, monday, monday);
            assertThat(recorded.summary().status()).isEqualTo(LeaveStatus.APPROVED);
            assertThat(recorded.summary().selfRecorded()).isTrue();
            assertThat(day(meena, monday).getStatus()).isEqualTo(StaffAttendanceStatus.LEAVE);
            // Nobody to tell.
            assertThat(inbox(head)).doesNotContain(NotificationType.LEAVE);
            assertThat(as(head, () -> leave.list(null))).isEmpty();
        }

        @Test
        @DisplayName("with a principal in the school, the admin's own leave waits for the principal as usual")
        void principalDecides() {
            Long office = user(schoolId, "SCHOOL_ADMIN", "Office");
            assertThat(as(kavitha.userId(), () -> leave.preview(new LeavePreviewRequest(LeaveType.CASUAL, monday, monday, false)))
                    .recordedDirectly()).isFalse();
            LeaveDetail asked = ask(kavitha, LeaveType.CASUAL, monday, monday);
            assertThat(asked.summary().status()).isEqualTo(LeaveStatus.REQUESTED);
            assertThat(asked.summary().selfRecorded()).isFalse();
            assertThat(office).isNotNull();
        }
    }

    @Nested
    @DisplayName("Calling off")
    class CallingOff {

        @Test
        @DisplayName("a waiting request is withdrawn; approved leave not yet begun is cancelled and its days given back")
        void beforeItStarts() {
            LeaveDetail waiting = ask(kavitha, LeaveType.CASUAL, monday, monday);
            assertThat(as(kavitha.userId(), () -> leave.cancel(waiting.summary().id())).summary().status())
                    .isEqualTo(LeaveStatus.CANCELLED);

            LeaveDetail approved = ask(kavitha, LeaveType.CASUAL, monday, monday.plusDays(1));
            as(principal, () -> leave.approve(approved.summary().id()));
            assertThat(day(kavitha, monday)).isNotNull();

            LeaveDetail off = as(kavitha.userId(), () -> leave.cancel(approved.summary().id()));
            assertThat(off.summary().status()).isEqualTo(LeaveStatus.CANCELLED);
            assertThat(day(kavitha, monday)).isNull();
            assertThat(day(kavitha, monday.plusDays(1))).isNull();
            assertThat(inbox(principal)).filteredOn(t -> t == NotificationType.LEAVE).hasSizeGreaterThanOrEqualTo(3);
        }

        @Test
        @DisplayName("leave under way is cut short at today: the days after it are given back, today and before stay")
        void underWay() {
            LocalDate start = today.getDayOfWeek() == DayOfWeek.MONDAY ? today.minusDays(2) : today.minusDays(1);
            LeaveDetail sick = ask(kavitha, LeaveType.SICK, start, today.plusDays(9));
            as(principal, () -> leave.approve(sick.summary().id()));

            LeaveDetail cut = as(kavitha.userId(), () -> leave.cancel(sick.summary().id()));
            assertThat(cut.summary().status()).isEqualTo(LeaveStatus.APPROVED);
            assertThat(cut.summary().cutShortOn()).isEqualTo(today);
            for (int i = 1; i <= 9; i++) {
                assertThat(day(kavitha, today.plusDays(i))).isNull();
            }
            if (today.getDayOfWeek() != DayOfWeek.SUNDAY) {
                assertThat(day(kavitha, today).getStatus()).isEqualTo(StaffAttendanceStatus.LEAVE);
            }
            assertThatThrownBy(() -> as(kavitha.userId(), () -> leave.cancel(sick.summary().id())))
                    .hasMessageContaining("already been taken");
        }

        @Test
        @DisplayName("only your own: someone else's request cannot be called off by you")
        void notYours() {
            Person anita = staffWithLogin("Anita", StaffType.TEACHING, "TEACHER");
            LeaveDetail hers = ask(anita, LeaveType.CASUAL, monday, monday);
            assertThatThrownBy(() -> as(kavitha.userId(), () -> leave.cancel(hers.summary().id())))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Principal away (owner, 2026-12-07)")
    class PrincipalAwayButton {

        @Autowired private PrincipalAway away;

        private Person usha;
        private Long office;
        private Person ravi;

        /** A school with a principal who has a staff record, an admin who approves leave, and a teacher. */
        @BeforeEach
        void school() {
            schoolId = newSchool("Away");
            // Every day a school day, so "today" can be marked whichever day the suite runs.
            in(schoolId, () -> calendar.updateSettings(new com.schoolmanagement.attendance.dto.AttendanceSettingsRequest(
                    java.util.EnumSet.allOf(DayOfWeek.class), new BigDecimal("75.00"), false, false)));
            usha = staffWithLogin("Usha", StaffType.TEACHING, "PRINCIPAL");
            office = user(schoolId, "SCHOOL_ADMIN", "Office");
            ravi = staffWithLogin("Ravi", StaffType.TEACHING, "TEACHER");
        }

        @Test
        @DisplayName("the principal marks themself away: the admin decides and is told; back, and the principal decides again")
        void awayAndBack() throws Exception {
            as(usha.userId(), () -> away.markAway(today.plusDays(3)));
            PrincipalAway.Status status = as(ravi.userId(), () -> away.status());
            assertThat(status.away()).isTrue();
            assertThat(status.until()).isEqualTo(today.plusDays(3));
            // Kept as "Leave" days in the principal's staff attendance.
            assertThat(day(usha, today).getStatus()).isEqualTo(StaffAttendanceStatus.LEAVE);
            assertThat(day(usha, today).getRemarks()).isEqualTo(PrincipalAway.REMARK);

            LeaveDetail asked = ask(ravi, LeaveType.CASUAL, monday, monday);
            assertThat(inbox(office)).contains(NotificationType.LEAVE);
            mvc.perform(get("/api/v1/auth/me").header("Authorization", token(office)))
                    .andExpect(jsonPath("$.decidesLeave").value(true));
            mvc.perform(get("/api/v1/leave/requests").header("Authorization", token(office)))
                    .andExpect(jsonPath("$.length()").value(1));

            as(usha.userId(), () -> away.back());
            assertThat(as(ravi.userId(), () -> away.status()).away()).isFalse();
            assertThat(day(usha, today)).isNull();
            mvc.perform(post("/api/v1/leave/requests/{id}/approve", asked.summary().id()).header("Authorization", token(office)))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/v1/leave/requests/{id}/approve", asked.summary().id()).header("Authorization", token(usha.userId())))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("an admin who approves leave may mark the principal away; a teacher may not")
        void whoMay() throws Exception {
            String body = "{\"until\":\"%s\"}".formatted(today.plusDays(1));
            mvc.perform(post("/api/v1/leave/principal-away").header("Authorization", token(ravi.userId()))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/leave/principal-away").header("Authorization", token(office))
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.away").value(true));
            mvc.perform(get("/api/v1/leave/principal-away").header("Authorization", token(ravi.userId())))
                    .andExpect(jsonPath("$.away").value(true)).andExpect(jsonPath("$.canChange").value(false));
        }

        @Test
        @DisplayName("two principals: one away and one here, the one here decides; the admin still does not")
        void twoPrincipals() {
            Person second = staffWithLogin("Lata", StaffType.TEACHING, "PRINCIPAL");
            as(usha.userId(), () -> away.markAway(today.plusDays(2)));
            assertThat(as(ravi.userId(), () -> away.status()).away()).isFalse();
            assertThat(in(schoolId, () -> away.principalsHere(schoolId))).containsExactly(second.userId());
        }

        @Test
        @DisplayName("a principal with no staff record cannot be marked away: add them under Teachers & staff first")
        void needsStaffRecord() {
            schoolId = newSchool("NoRecord");
            Long bare = user(schoolId, "PRINCIPAL", "Asha");
            assertThatThrownBy(() -> as(bare, () -> away.markAway(today)))
                    .hasMessageContaining("Add the principal under Teachers & staff first");
        }
    }

    @Nested
    @DisplayName("Who sees what")
    class Access {

        @Test
        @DisplayName("the list for deciders never carries the reason; the detail does, for the decider and the person who asked")
        void reasonOnlyInDetail() throws Exception {
            LeaveDetail asked = ask(kavitha, LeaveType.SICK, monday, monday);
            mvc.perform(get("/api/v1/leave/requests").header("Authorization", token(principal)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].name").value("Kavitha Rao"))
                    .andExpect(jsonPath("$[0].days").value("1"))
                    .andExpect(jsonPath("$[0].reason").doesNotExist());
            mvc.perform(get("/api/v1/leave/requests/{id}", asked.summary().id()).header("Authorization", token(principal)))
                    .andExpect(jsonPath("$.reason").value("Fever and a doctor's visit"));
            mvc.perform(get("/api/v1/leave/requests/{id}", asked.summary().id()).header("Authorization", token(kavitha.userId())))
                    .andExpect(jsonPath("$.reason").value("Fever and a doctor's visit"));

            // Another teacher: not the list, not the detail.
            Person anita = staffWithLogin("Anita", StaffType.TEACHING, "TEACHER");
            mvc.perform(get("/api/v1/leave/requests").header("Authorization", token(anita.userId())))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/leave/requests/{id}", asked.summary().id()).header("Authorization", token(anita.userId())))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/v1/leave/requests/{id}/approve", asked.summary().id()).header("Authorization", token(anita.userId())))
                    .andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("the principal has no My leave (owner, 2026-12-07): refused asking, previewing, listing and calling off; a teacher still can")
        void principalHasNoOwnLeave() throws Exception {
            Person usha = staffWithLogin("Usha", StaffType.TEACHING, "PRINCIPAL");
            String body = """
                    {"leaveType":"CASUAL","fromDate":"%s","toDate":"%s","halfDay":false,"reason":"Family function"}
                    """.formatted(monday, monday);
            String preview = """
                    {"leaveType":"CASUAL","fromDate":"%s","toDate":"%s","halfDay":false}
                    """.formatted(monday, monday);

            mvc.perform(get("/api/v1/leave/mine").header("Authorization", token(usha.userId())))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/leave/preview").header("Authorization", token(usha.userId()))
                    .contentType(MediaType.APPLICATION_JSON).content(preview))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/leave").header("Authorization", token(usha.userId()))
                    .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            LeaveDetail kavithas = ask(kavitha, LeaveType.CASUAL, monday.plusDays(1), monday.plusDays(1));
            mvc.perform(post("/api/v1/leave/{id}/cancel", kavithas.summary().id()).header("Authorization", token(usha.userId())))
                    .andExpect(status().isForbidden());
            // Deciding is untouched: the principal still lists and approves others' leave.
            mvc.perform(get("/api/v1/leave/requests").header("Authorization", token(usha.userId())))
                    .andExpect(status().isOk());

            // The teacher keeps My leave over the wire.
            mvc.perform(get("/api/v1/leave/mine").header("Authorization", token(kavitha.userId())))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/v1/leave/preview").header("Authorization", token(kavitha.userId()))
                    .contentType(MediaType.APPLICATION_JSON).content(preview))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/v1/leave").header("Authorization", token(kavitha.userId()))
                    .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().is2xxSuccessful());
            mvc.perform(post("/api/v1/leave/{id}/cancel", kavithas.summary().id()).header("Authorization", token(kavitha.userId())))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("the principal decides (owner, 2026-12-07, b): an admin in a school with a principal sees no list and cannot approve")
        void principalDecides() throws Exception {
            LeaveDetail asked = ask(kavitha, LeaveType.CASUAL, monday, monday);
            Long office = user(schoolId, "SCHOOL_ADMIN", "Office");
            mvc.perform(get("/api/v1/leave/requests").header("Authorization", token(office)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(post("/api/v1/leave/requests/{id}/approve", asked.summary().id()).header("Authorization", token(office)))
                    .andExpect(status().isNotFound());
            mvc.perform(get("/api/v1/auth/me").header("Authorization", token(office)))
                    .andExpect(jsonPath("$.decidesLeave").value(false));
            mvc.perform(get("/api/v1/auth/me").header("Authorization", token(principal)))
                    .andExpect(jsonPath("$.decidesLeave").value(true));
            // The principal still decides it.
            mvc.perform(post("/api/v1/leave/requests/{id}/approve", asked.summary().id()).header("Authorization", token(principal)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("a school with no principal: the admin decides staff leave, as in a village school run by one admin")
        void adminWithoutPrincipal() throws Exception {
            schoolId = newSchool("NoHead");
            Long office = user(schoolId, "SCHOOL_ADMIN", "Office");
            Person ravi = staffWithLogin("Ravi", StaffType.TEACHING, "TEACHER");
            LeaveDetail asked = ask(ravi, LeaveType.CASUAL, monday, monday);
            mvc.perform(get("/api/v1/auth/me").header("Authorization", token(office)))
                    .andExpect(jsonPath("$.decidesLeave").value(true));
            mvc.perform(get("/api/v1/leave/requests").header("Authorization", token(office)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
            mvc.perform(post("/api/v1/leave/requests/{id}/approve", asked.summary().id()).header("Authorization", token(office)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("signed in, a login says whether it is a staff member: an office-only admin is not")
        void staffMemberFlag() throws Exception {
            mvc.perform(get("/api/v1/auth/me").header("Authorization", token(kavitha.userId())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.staffMember").value(true));
            Long office = user(schoolId, "SCHOOL_ADMIN", "Office");
            mvc.perform(get("/api/v1/auth/me").header("Authorization", token(office)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.staffMember").value(false));
        }

        @Test
        @DisplayName("my leave lists my requests and the approved days taken this year by type")
        void mine() {
            LeaveDetail a = ask(kavitha, LeaveType.CASUAL, monday, monday.plusDays(1));
            as(principal, () -> leave.approve(a.summary().id()));
            ask(kavitha, LeaveType.SICK, monday.plusDays(3), monday.plusDays(3));

            var mine = as(kavitha.userId(), () -> leave.mine());
            assertThat(mine.requests()).hasSize(2);
            if (!monday.isAfter(mine.yearTo())) {
                assertThat(mine.taken()).extracting(t -> t.leaveType() + " " + t.days()).containsExactly("CASUAL 2");
            }
        }

        @Test
        @DisplayName("schools are kept apart: another school's principal cannot see or decide")
        void schoolsApart() {
            LeaveDetail asked = ask(kavitha, LeaveType.CASUAL, monday, monday);
            Long other = newSchool("Other");
            Long theirPrincipal = user(other, "PRINCIPAL", "Meena");
            signIn(other, theirPrincipal);
            assertThat(in(other, () -> leave.list(null))).isEmpty();
            assertThatThrownBy(() -> in(other, () -> leave.approve(asked.summary().id())))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }
}
