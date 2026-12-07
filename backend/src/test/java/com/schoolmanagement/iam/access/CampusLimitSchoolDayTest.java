package com.schoolmanagement.iam.access;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * The campus limit, step 3: classes and the school day, and admission enquiries (owner, 2026-12-01). An admin of
 * campus A gets nothing from campus B from any class, section, register, enrolment, result, timetable, holiday,
 * period, staff attendance, assignment or enquiry endpoint, and no error either; an enquiry with no campus is seen
 * only by those who see every campus. The principal still sees everything.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Campus limit: classes, the school day and enquiries")
class CampusLimitSchoolDayTest {

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private SchoolRef school;
    private Long principal;
    private Long branchAdmin;
    private StudentRef studentB;
    private UUID staffB;
    private UUID slotB;
    private UUID enquiryA;
    private UUID enquiryB;
    private UUID enquiryNone;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        PortalFixture fixture = new PortalFixture(context);
        school = fixture.school("Branch day");
        principal = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow());
        branchAdmin = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        for (Long id : List.of(principal, branchAdmin)) {
            jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", id);
        }
        UUID a = campus("North");
        UUID b = campus("South");

        // The fixture's class (and its sections) belongs to campus B; a student of campus B is enrolled in it.
        as(() -> jdbc.update("UPDATE school_classes SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE uuid = ?",
                b, school.grade().id()));
        studentB = fixture.enrolled(school, "Bina", school.sectionA());
        as(() -> jdbc.update("UPDATE students SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE id = ?", b, studentB.id()));
        Long teacherB = fixture.teacher(school, "Bela");
        staffB = as(() -> {
            jdbc.update("UPDATE staff SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE user_id = ?", b, teacherB);
            return jdbc.queryForObject("SELECT uuid FROM staff WHERE user_id = ?", UUID.class, teacherB);
        });

        as(() -> {
            holiday("South Fair", b);
            holiday("All Fair", null);
            return null;
        });
        slotB = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO period_slots (uuid, school_id, campus_id, period_number, start_time, end_time, is_break, created_at, updated_at)
                VALUES (?, ?, (SELECT id FROM campuses WHERE uuid = ?), 9, '15:00', '15:40', FALSE, NOW(), NOW())""",
                slotB, school.id(), b));
        enquiryA = enquiry("ENQ-A", a);
        enquiryB = enquiry("ENQ-B", b);
        enquiryNone = enquiry("ENQ-N", null);

        UUID adminUuid = as(() -> userRepository.findById(branchAdmin).orElseThrow().getUuid());
        TenantContext.runAs(school.id(), () -> access.change(adminUuid, EnumSet.of(AdminFeature.ADMISSIONS,
                AdminFeature.ENQUIRIES, AdminFeature.EXAMS, AdminFeature.MARKS, AdminFeature.STAFF_ATTENDANCE,
                AdminFeature.STAFF_RECORDS, AdminFeature.TIMETABLE,
                // Switches since V77 (2026-12-06); admins at the time kept them.
                AdminFeature.STUDENT_ATTENDANCE, AdminFeature.APPROVE_LEAVE), a));
        TenantContext.clear();
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("classes, sections, registers, enrolments, results, timetable and assignments of campus B: nothing, and no error")
    void classesAndTheSchoolDay() throws Exception {
        String grade = school.grade().id().toString();
        String section = school.sectionA().id().toString();
        String student = studentB.uuid().toString();
        nothingFrom("/api/v1/academics/classes", grade);
        nothingFrom("/api/v1/academics/sections", section);
        nothingFrom("/api/v1/attendance/roster?sectionId=" + section + "&date=2026-04-06", student);
        nothingFrom("/api/v1/attendance/sections", section);
        nothingFrom("/api/v1/attendance/summary/" + student + "?from=2026-04-01&to=2026-12-31", student);
        nothingFrom("/api/v1/enrollments/sections/" + section, student);
        nothingFrom("/api/v1/enrollments/students/" + student, section);
        nothingFrom("/api/v1/enrollments/students/" + student + "/current", section);
        nothingFrom("/api/v1/results/students/" + student, student);
        nothingFrom("/api/v1/timetable?sectionId=" + section, section);
        nothingFrom("/api/v1/teacher-assignments/sections/" + section, section);
        nothingFrom("/api/v1/dashboard/classes", section);
        nothingFrom("/api/v1/leave/students", student);
        // The principal still sees campus B.
        assertThat(body(principal, "/api/v1/academics/classes")).contains(grade);
        assertThat(body(principal, "/api/v1/enrollments/sections/" + section)).contains(student);
    }

    @Test
    @DisplayName("holidays and period timings: their campus and the school-wide ones, never campus B's")
    void holidaysAndPeriods() throws Exception {
        String holidays = body(branchAdmin, "/api/v1/attendance/holidays?from=2026-01-01&to=2026-12-31");
        assertThat(holidays).contains("All Fair").doesNotContain("South Fair");
        nothingFrom("/api/v1/timetable/period-slots", slotB.toString());
        assertThat(body(principal, "/api/v1/attendance/holidays?from=2026-01-01&to=2026-12-31")).contains("South Fair");
    }

    @Test
    @DisplayName("staff attendance and a campus B teacher's timetable: nothing")
    void staffSchoolDay() throws Exception {
        nothingFrom("/api/v1/staff-attendance/day", staffB.toString());
        nothingFrom("/api/v1/timetable/teacher/" + staffB, staffB.toString());
    }

    @Test
    @DisplayName("enquiries: their campus only; campus B's and those with no campus are not listed or found; the principal sees all")
    void enquiries() throws Exception {
        String mine = body(branchAdmin, "/api/v1/enquiries?size=100");
        assertThat(mine).contains(enquiryA.toString()).doesNotContain(enquiryB.toString(), enquiryNone.toString());
        assertThat(response(branchAdmin, "/api/v1/enquiries/" + enquiryB).getStatus()).isEqualTo(404);
        assertThat(response(branchAdmin, "/api/v1/enquiries/" + enquiryNone).getStatus()).isEqualTo(404);
        assertThat(response(branchAdmin, "/api/v1/enquiries/counts").getStatus()).isEqualTo(200);
        assertThat(body(principal, "/api/v1/enquiries?size=100"))
                .contains(enquiryA.toString(), enquiryB.toString(), enquiryNone.toString());
    }

    // =====================================================================

    /** The branch admin's answer: no error, and none of campus B's markers in it. */
    private void nothingFrom(String path, String... markers) throws Exception {
        MockHttpServletResponse reply = response(branchAdmin, path);
        assertThat(reply.getStatus()).as(path + " " + reply.getContentAsString()).isLessThan(500).isNotEqualTo(403)
                .isNotEqualTo(400);
        if (reply.getStatus() == 200) {
            assertThat(reply.getContentAsString()).as(path).doesNotContain(markers);
        } else {
            // Not found: an error page names only what was asked for.
            assertThat(reply.getStatus()).as(path).isEqualTo(404);
        }
    }

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, school.id(), name, (name + id.toString().substring(0, 6)).toUpperCase()));
        return id;
    }

    private void holiday(String name, UUID campus) {
        jdbc.update("""
                INSERT INTO holidays (uuid, school_id, campus_id, holiday_date, name, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, (SELECT id FROM campuses WHERE uuid = ?), DATE '2026-08-20', ?, NOW(), NOW())""",
                school.id(), campus, name);
    }

    private UUID enquiry(String number, UUID campus) {
        UUID id = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO admission_enquiries (uuid, school_id, campus_id, enquiry_number, status, source, child_first_name,
                    child_last_name, parent_first_name, parent_last_name, relationship, phone, status_changed_at, created_at, updated_at)
                VALUES (?, ?, (SELECT id FROM campuses WHERE uuid = ?), ?, 'NEW', 'WALK_IN', 'Child', 'One', 'Parent', 'One',
                    'FATHER', '9876543210', NOW(), NOW(), NOW())""",
                id, school.id(), campus, number + "-" + school.id()));
        return id;
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }

    private MockHttpServletResponse response(Long userId, String path) throws Exception {
        return mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse();
    }

    private String body(Long userId, String path) throws Exception {
        return response(userId, path).getContentAsString();
    }

    private String token(Long userId) {
        User user = as(() -> userRepository.findById(userId).orElseThrow());
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }
}
