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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * The campus limit, step 5: reports, exports, printouts and the top search (owner, 2026-12-02). For every report
 * (on screen, CSV, Excel and PDF), the exam and ID card printouts, the top search and the parent messages log, an
 * admin of campus A gets nothing from campus B, and no error. The principal still sees the whole school.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Campus limit: reports, exports, printouts and search")
class CampusLimitReportsTest {

    /** What only campus B has: a student, a teacher, a receipt, an expense and a message. */
    private static final String[] CAMPUS_B = {"Bina", "Bela", "RCP-B", "Chalk South", "Hello Bina"};

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private PortalFixture fixture;
    private SchoolRef school;
    private Long principal;
    private Long branchAdmin;
    private StudentRef studentB;
    private UUID exam;
    private final String today = LocalDate.now().toString();

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Branch reports");
        principal = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow());
        branchAdmin = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        for (Long id : List.of(principal, branchAdmin)) {
            jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", id);
        }
        UUID a = campus("North");
        UUID b = campus("South");
        // The fixture's class is shared by every campus; one student of each campus is in its first section.
        StudentRef studentA = fixture.enrolled(school, "Asha", school.sectionA());
        studentB = fixture.enrolled(school, "Bina", school.sectionA());
        Long teacherA = fixture.teacher(school, "Anil");
        Long teacherB = fixture.teacher(school, "Bela");
        as(() -> {
            jdbc.update("UPDATE students SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE id = ?", a, studentA.id());
            jdbc.update("UPDATE students SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE id = ?", b, studentB.id());
            jdbc.update("UPDATE staff SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE user_id = ?", a, teacherA);
            jdbc.update("UPDATE staff SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE user_id = ?", b, teacherB);
            payment(studentA, "RCP-A", "300.00");
            payment(studentB, "RCP-B", "500.00");
            invoice(studentA, "INV-A");
            invoice(studentB, "INV-B");
            expense("Chalk North", a);
            expense("Chalk South", b);
            message(studentA, "Hello Asha");
            message(studentB, "Hello Bina");
            return null;
        });
        exam = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO exams (uuid, school_id, session_id, name, start_date, end_date, status, created_at, updated_at)
                VALUES (?, ?, (SELECT id FROM academic_sessions WHERE school_id = ? ORDER BY is_current DESC, id LIMIT 1),
                    'Term 1', DATE '2026-09-01', DATE '2026-09-10', 'COMPLETED', NOW(), NOW())""",
                exam, school.id(), school.id()));

        UUID adminUuid = as(() -> userRepository.findById(branchAdmin).orElseThrow().getUuid());
        EnumSet<AdminFeature> all = EnumSet.copyOf(AdminFeature.everything());
        all.removeAll(AdminFeature.WHOLE_SCHOOL);
        TenantContext.runAs(school.id(), () -> access.change(adminUuid, all, a));
        TenantContext.clear();
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("every report, on screen and as CSV, has nothing from campus B; Excel and PDF answer without error")
    void everyReport() throws Exception {
        JsonNode reports = json.readTree(body(branchAdmin, "/api/v1/reports"));
        List<String> checked = new ArrayList<>();
        for (JsonNode report : reports) {
            String id = report.get("id").asText();
            String query = parameters(report.get("parameters"));
            for (String format : List.of("", "/export")) {
                MockHttpServletResponse reply = response(branchAdmin, "/api/v1/reports/" + id + format + query);
                assertThat(reply.getStatus()).as(id + format + " " + reply.getContentAsString()).isEqualTo(200);
                assertThat(reply.getContentAsString()).as(id + format).doesNotContain(CAMPUS_B);
            }
            for (String format : List.of("/xlsx", "/pdf")) {
                assertThat(response(branchAdmin, "/api/v1/reports/" + id + format + query).getStatus())
                        .as(id + format).isEqualTo(200);
            }
            checked.add(id);
        }
        assertThat(checked).as("the reports a branch admin can run").hasSizeGreaterThanOrEqualTo(10);
        // The principal's student list has campus B.
        assertThat(body(principal, "/api/v1/reports/students/export")).contains("Bina");
    }

    @Test
    @DisplayName("exam printouts and a section's ID cards: nothing from campus B")
    void printouts() throws Exception {
        String section = school.sectionA().id().toString();
        for (String path : List.of("/admit-cards?sectionId=" + section, "/marksheets?sectionId=" + section,
                "/tabulation?sectionId=" + section, "/timetable")) {
            nothingFrom("/api/v1/exam-prints/exams/" + exam + path);
        }
        nothingFrom("/api/v1/exam-prints/combined?sectionId=" + section + "&examIds=" + exam);
        assertThat(response(branchAdmin, "/api/v1/academics/sections/" + section + "/id-cards").getStatus()).isEqualTo(200);
        assertThat(response(branchAdmin, "/api/v1/academics/sections/" + section + "/id-cards/preview").getStatus()).isEqualTo(200);
        assertThat(response(branchAdmin, "/api/v1/staff/id-cards").getStatus()).isEqualTo(200);
        nothingFrom("/api/v1/staff-attendance/month?month=" + today.substring(0, 7));
    }

    @Test
    @DisplayName("the top search: a campus B student or teacher is not found by name")
    void search() throws Exception {
        nothingFrom("/api/v1/students?search=Bina&size=5");
        nothingFrom("/api/v1/staff?search=Bela&size=5");
        assertThat(body(branchAdmin, "/api/v1/students?search=Asha&size=5")).contains("Asha");
        assertThat(body(principal, "/api/v1/students?search=Bina&size=5")).contains("Bina");
    }

    @Test
    @DisplayName("the parent messages log: their campus's families only")
    void messages() throws Exception {
        String mine = body(branchAdmin, "/api/v1/messaging/messages?size=100");
        assertThat(mine).contains("Hello Asha").doesNotContain("Hello Bina");
        nothingFrom("/api/v1/messaging/summary");
        // The school's first admin sees every campus (the principal does not open this log).
        Long allCampuses = fixture.adminId(school);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", allCampuses);
        assertThat(body(allCampuses, "/api/v1/messaging/messages?size=100")).contains("Hello Bina");
    }

    // =====================================================================

    private void nothingFrom(String path) throws Exception {
        MockHttpServletResponse reply = response(branchAdmin, path);
        // 422: a printout this test's exam cannot make (no papers yet), said in plain words; never a server error.
        assertThat(reply.getStatus()).as(path + " " + reply.getContentAsString()).isIn(200, 422);
        assertThat(reply.getContentAsString()).as(path).doesNotContain(CAMPUS_B);
    }

    /** Fills each report parameter with something sensible for this school. */
    private String parameters(JsonNode specs) {
        StringBuilder query = new StringBuilder();
        for (JsonNode spec : specs) {
            String name = spec.get("name").asText();
            String value = switch (spec.get("kind").asText()) {
                // Within the longest range any report allows (93 days).
                case "DATE" -> name.toLowerCase().contains("from") ? LocalDate.now().minusDays(30).toString()
                        : LocalDate.now().plusDays(1).toString();
                case "MONTH" -> today.substring(0, 7);
                case "SECTION" -> school.sectionA().id().toString();
                case "CLASS" -> school.grade().id().toString();
                case "EXAM" -> exam.toString();
                default -> null;
            };
            if (value != null) {
                query.append(query.isEmpty() ? "?" : "&").append(name).append('=').append(value);
            }
        }
        return query.toString();
    }

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, school.id(), name, (name + id.toString().substring(0, 6)).toUpperCase()));
        return id;
    }

    private void payment(StudentRef student, String receipt, String amount) {
        jdbc.update("""
                INSERT INTO payments (uuid, school_id, student_id, receipt_number, amount, method, payment_date, status, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, 'CASH', CURRENT_DATE, 'COMPLETED', NOW(), NOW())""",
                school.id(), student.id(), receipt + "-" + school.id(), new BigDecimal(amount));
    }

    private void invoice(StudentRef student, String number) {
        jdbc.update("""
                INSERT INTO invoices (uuid, school_id, student_id, session_id, invoice_number, billing_period, issue_date, due_date,
                    gross_amount, net_amount, balance_amount, status, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, ?, (SELECT id FROM academic_sessions WHERE school_id = ? ORDER BY is_current DESC, id LIMIT 1),
                    ?, ?, DATE '2026-11-01', DATE '2026-11-10', 1000, 1000, 1000, 'OVERDUE', NOW(), NOW())""",
                school.id(), student.id(), school.id(), number + "-" + school.id(), today.substring(0, 7));
    }

    private void expense(String description, UUID campus) {
        jdbc.update("""
                INSERT INTO expenses (uuid, school_id, campus_id, category, description, amount, expense_date, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, (SELECT id FROM campuses WHERE uuid = ?), 'SUPPLIES', ?, 50, CURRENT_DATE, NOW(), NOW())""",
                school.id(), campus, description);
    }

    private void message(StudentRef student, String text) {
        jdbc.update("""
                INSERT INTO message_outbox (uuid, school_id, student_id, alert, channel, body, dedupe_key, status, send_after,
                    created_at, updated_at)
                VALUES (gen_random_uuid(), ?, ?, 'ABSENCE', 'SMS', ?, ?, 'SENT', NOW(), NOW(), NOW())""",
                school.id(), student.id(), text, text + "-" + school.id());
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
