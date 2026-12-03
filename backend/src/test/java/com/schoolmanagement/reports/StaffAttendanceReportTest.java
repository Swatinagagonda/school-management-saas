package com.schoolmanagement.reports;

import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.HolidayType;
import com.schoolmanagement.attendance.dto.HolidayRequest;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import com.schoolmanagement.attendance.staff.StaffCheckinService;
import com.schoolmanagement.attendance.staff.dto.MarkStaffDayRequest;
import com.schoolmanagement.attendance.staff.dto.ScanRequest;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportTable;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The two staff attendance reports.
 *
 * <p>The week of Monday 7 to Sunday 13 September 2026, Sundays off, with
 * Wednesday 9th a school holiday: five working days. Priya scans in on time
 * on Monday and late on Tuesday, is absent on Thursday and on leave on
 * Friday, and nobody marks Saturday. Ravi is never marked.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Staff attendance reports")
class StaffAttendanceReportTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final LocalDate MON = LocalDate.of(2026, 9, 7);
    private static final LocalDate SUN = LocalDate.of(2026, 9, 13);

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private ReportService reports;
    @Autowired private StaffService staffService;
    @Autowired private StaffCheckinService checkin;
    @Autowired private AttendanceCalendarService calendar;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Report");
        signInAs(schoolId, "SCHOOL_ADMIN");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "SR" + u, "sr" + u, premium)).getId();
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
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Report", "Reader");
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

    private StaffDetail hire(String first) {
        return as(() -> staffService.hire(new StaffRequest(
                first, "Teacher", Gender.FEMALE, "+919000000001", "Teacher", StaffType.TEACHING,
                LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20), null, null, null, null,
                "Mathematics", "MSc", 8, new BigDecimal("30000.00"), null)));
    }

    private void scan(StaffDetail staff, LocalDate day, int hour, int minute) {
        String code = as(() -> staffService.card(staff.id())).qrPayload();
        Instant at = ZonedDateTime.of(day, LocalTime.of(hour, minute), IST).toInstant();
        as(() -> checkin.scanAt(new ScanRequest(code, null, null, null), "127.0.0.1", at));
    }

    private void mark(StaffDetail staff, LocalDate day, StaffAttendanceStatus status) {
        as(() -> checkin.markDay(new MarkStaffDayRequest(day,
                List.of(new MarkStaffDayRequest.Entry(staff.id(), status, null)))));
    }

    private ReportTable run(String id) {
        return run(id, MON, SUN);
    }

    private ReportTable run(String id, LocalDate from, LocalDate to) {
        return as(() -> reports.run(id, new ReportParameters(Map.of("from", from.toString(), "to", to.toString()))));
    }

    private void week() {
        StaffDetail priya = hire("Priya");
        hire("Ravi");
        as(() -> calendar.createHoliday(new HolidayRequest(MON.plusDays(2), "Founders' day", HolidayType.SCHOOL, null)));
        scan(priya, MON, 8, 50);
        scan(priya, MON.plusDays(1), 9, 20);
        mark(priya, MON.plusDays(2), StaffAttendanceStatus.PRESENT);   // a holiday: not counted
        mark(priya, MON.plusDays(3), StaffAttendanceStatus.ABSENT);
        mark(priya, MON.plusDays(4), StaffAttendanceStatus.LEAVE);
        mark(priya, SUN, StaffAttendanceStatus.PRESENT);               // Sunday: not counted
    }

    @Test
    @DisplayName("the summary counts working days only, with the percentage over marked days and the average entry time")
    void summary() {
        week();

        ReportTable table = run("staff-attendance-summary");

        assertThat(table.rows()).hasSize(2);
        // Employee No, Name, Designation, Working, Present, Late, Half, Absent, Leave, Not Marked, %, Avg Entry, Scanned
        assertThat(table.rows().get(0)).containsSubsequence("Priya Teacher", "Teacher",
                "5", "1", "1", "0", "1", "1", "1", "66.67", "09:05", "2");
        assertThat(table.rows().get(1)).containsSubsequence("Ravi Teacher", "Teacher",
                "5", "0", "0", "0", "0", "0", "5", "-", "-", "0");
    }

    @Test
    @DisplayName("day by day lists every working day with the status and entry time, and Not marked where there is none")
    void daily() {
        week();

        ReportTable table = run("staff-attendance-daily");

        assertThat(table.rows()).hasSize(10);
        assertThat(table.rows().get(0)).containsExactly(
                "2026-09-07", "Mon", table.rows().get(0).get(2), "Priya Teacher", "Present", "08:50", "Scan",
                "127.0.0.1");
        assertThat(table.rows().get(2)).contains("2026-09-08", "Priya Teacher", "Late", "09:20", "Scan");
        assertThat(table.rows()).noneMatch(row -> row.get(0).equals("2026-09-09") || row.get(0).equals("2026-09-13"));
        assertThat(table.rows()).anyMatch(row -> row.get(0).equals("2026-09-12")
                && row.get(3).equals("Priya Teacher") && row.get(4).equals("Not marked") && row.get(6).equals("-"));
        assertThat(table.rows()).anyMatch(row -> row.get(0).equals("2026-09-10")
                && row.get(4).equals("Absent") && row.get(5).equals("-") && row.get(6).equals("By hand")
                && row.get(7).equals("-"));
    }

    @Test
    @DisplayName("a range longer than 93 days is refused")
    void range() {
        assertThatThrownBy(() -> run("staff-attendance-summary", MON, MON.plusDays(93)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("93 days");
    }

    @Test
    @DisplayName("another school's report has only its own staff")
    void schools() {
        week();
        Long other = newSchool("Other");

        ReportTable theirs = in(other, () -> reports.run("staff-attendance-summary",
                new ReportParameters(Map.of("from", MON.toString(), "to", SUN.toString()))));

        assertThat(theirs.rows()).isEmpty();
    }

    @Test
    @DisplayName("needs staff_attendance:read: listed for admins, refused to teachers and accountants")
    void permissions() {
        assertThat(as(() -> reports.catalogue())).extracting(ReportDefinition::id)
                .contains("staff-attendance-summary", "staff-attendance-daily");

        for (String role : List.of("TEACHER", "ACCOUNTANT")) {
            signInAs(schoolId, role);
            assertThat(as(() -> reports.catalogue())).extracting(ReportDefinition::id)
                    .doesNotContain("staff-attendance-summary", "staff-attendance-daily");
            assertThatThrownBy(() -> run("staff-attendance-daily")).isInstanceOf(AccessDeniedException.class);
        }
    }
}
