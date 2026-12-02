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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * The campus limit, step 2: people (owner, 2026-12-01). An admin of campus A gets nothing from campus B, and nothing
 * with no campus, from every people list, detail, export and print; their own campus works; the principal still sees
 * everything. The limit is one rule in the database (V70), published for the request by the transaction manager.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Campus limit: people")
class CampusLimitPeopleTest {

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
    private StudentRef studentA;
    private StudentRef studentB;
    private StudentRef studentNone;
    private UUID staffA;
    private UUID staffB;
    private Long campusA;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        PortalFixture fixture = new PortalFixture(context);
        school = fixture.school("Branches");
        principal = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow());
        branchAdmin = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        for (Long id : List.of(principal, branchAdmin)) {
            jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", id);
        }
        UUID a = campus("North");
        UUID b = campus("South");
        campusA = as(() -> jdbc.queryForObject("SELECT id FROM campuses WHERE uuid = ?", Long.class, a));

        studentA = fixture.admitted(school, "Asha");
        studentB = fixture.admitted(school, "Bina");
        studentNone = fixture.admitted(school, "Nobody");
        placeStudent(studentA, a);
        placeStudent(studentB, b);
        staffA = staffIn(fixture.teacher(school, "Anil"), a);
        staffB = staffIn(fixture.teacher(school, "Bela"), b);

        UUID adminUuid = as(() -> userRepository.findById(branchAdmin).orElseThrow().getUuid());
        TenantContext.runAs(school.id(), () -> access.change(adminUuid, java.util.EnumSet.of(
                AdminFeature.ADMISSIONS, AdminFeature.REMOVE_STUDENTS, AdminFeature.STAFF_RECORDS,
                AdminFeature.STAFF_ATTENDANCE, AdminFeature.STAFF_SALARY, AdminFeature.ID_CARDS), a));
        TenantContext.clear();
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("student lists: their campus only; another campus and no campus are not listed; the principal sees all")
    void studentLists() throws Exception {
        String mine = body(branchAdmin, get("/api/v1/students?size=100"));
        assertThat(mine).contains(studentA.uuid().toString())
                .doesNotContain(studentB.uuid().toString(), studentNone.uuid().toString());
        String all = body(principal, get("/api/v1/students?size=100"));
        assertThat(all).contains(studentA.uuid().toString(), studentB.uuid().toString(), studentNone.uuid().toString());
    }

    @Test
    @DisplayName("a student of another campus: every detail, form, receipt, document, photo and ID card is not found")
    void studentDetailsAndPrints() throws Exception {
        for (String path : List.of("", "/admission-form", "/admission-form.pdf", "/admission-receipt", "/documents",
                "/documents/proof", "/id-card", "/id-card/preview", "/photo")) {
            assertThat(status(branchAdmin, get("/api/v1/students/" + studentB.uuid() + path))).as("B " + path).isEqualTo(404);
            assertThat(status(branchAdmin, get("/api/v1/students/" + studentNone.uuid() + path))).as("none " + path).isEqualTo(404);
        }
        for (String path : List.of("", "/admission-form", "/admission-form.pdf", "/documents", "/id-card")) {
            assertThat(status(branchAdmin, get("/api/v1/students/" + studentA.uuid() + path))).as("A " + path).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("a student of another campus cannot be changed, have their status changed, or be removed")
    void studentChanges() throws Exception {
        assertThat(status(branchAdmin, patch("/api/v1/students/" + studentB.uuid() + "/status")
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"INACTIVE\"}"))).isIn(400, 404);
        assertThat(status(branchAdmin, delete("/api/v1/students/" + studentB.uuid()))).isEqualTo(404);
        assertThat(as(() -> jdbc.queryForObject("SELECT deleted_at IS NULL FROM students WHERE id = ?", Boolean.class,
                studentB.id()))).as("still there").isTrue();
    }

    @Test
    @DisplayName("a student a branch admin adds goes into their campus, and stays visible to them")
    void newStudentInTheirCampus() throws Exception {
        String reply = body(branchAdmin, post("/api/v1/students").contentType(MediaType.APPLICATION_JSON).content("""
                {"firstName":"New","lastName":"Pupil","dateOfBirth":"2016-02-02","gender":"FEMALE","admissionDate":"2026-04-01"}"""));
        assertThat(reply).contains("\"id\"");
        Long campus = as(() -> jdbc.queryForObject(
                "SELECT campus_id FROM students WHERE first_name = 'New' AND school_id = ?", Long.class, school.id()));
        assertThat(campus).isEqualTo(campusA);
    }

    @Test
    @DisplayName("staff lists: their campus only, in the list, the teachers, the check-in cards; the principal sees all")
    void staffLists() throws Exception {
        for (String path : List.of("/api/v1/staff?size=100", "/api/v1/staff/teachers", "/api/v1/staff/checkin-cards")) {
            String mine = body(branchAdmin, get(path));
            assertThat(mine).as(path).contains(staffA.toString()).doesNotContain(staffB.toString());
        }
        assertThat(body(principal, get("/api/v1/staff?size=100"))).contains(staffA.toString(), staffB.toString());
    }

    @Test
    @DisplayName("a staff member of another campus: detail, joining form, cards, documents, photo and ID card are not found")
    void staffDetailsAndPrints() throws Exception {
        for (String path : List.of("", "/joining-form.pdf", "/checkin-card", "/card", "/documents", "/documents/proof",
                "/id-card", "/id-card/preview", "/photo")) {
            assertThat(status(branchAdmin, get("/api/v1/staff/" + staffB + path))).as("B " + path).isEqualTo(404);
        }
        for (String path : List.of("", "/joining-form.pdf", "/documents", "/id-card")) {
            assertThat(status(branchAdmin, get("/api/v1/staff/" + staffA + path))).as("A " + path).isEqualTo(200);
        }
        assertThat(status(branchAdmin, delete("/api/v1/staff/" + staffB))).isEqualTo(404);
    }

    @Test
    @DisplayName("everyone else is unchanged: an All campuses admin sees every campus")
    void allCampusesAdmin() throws Exception {
        UUID adminUuid = as(() -> userRepository.findById(branchAdmin).orElseThrow().getUuid());
        TenantContext.runAs(school.id(), () -> access.change(adminUuid, java.util.EnumSet.of(AdminFeature.ADMISSIONS), null));
        TenantContext.clear();
        assertThat(body(branchAdmin, get("/api/v1/students?size=100")))
                .contains(studentA.uuid().toString(), studentB.uuid().toString(), studentNone.uuid().toString());
    }

    // =====================================================================

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, school.id(), name, (name + id.toString().substring(0, 6)).toUpperCase()));
        return id;
    }

    private void placeStudent(StudentRef student, UUID campus) {
        as(() -> jdbc.update("UPDATE students SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE id = ?",
                campus, student.id()));
    }

    private UUID staffIn(Long userId, UUID campus) {
        return as(() -> {
            jdbc.update("UPDATE staff SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE user_id = ?", campus, userId);
            return jdbc.queryForObject("SELECT uuid FROM staff WHERE user_id = ?", UUID.class, userId);
        });
    }

    private <T> T as(java.util.function.Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }

    private int status(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse().getStatus();
    }

    private String body(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse().getContentAsString();
    }

    private String token(Long userId) {
        User user = as(() -> userRepository.findById(userId).orElseThrow());
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }
}
