package com.schoolmanagement.iam.access;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.iam.access.AdminFeature.FeesLevel;
import com.schoolmanagement.iam.permission.Permission;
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

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Admin access (owner, 2026-11-30): the principal chooses which features each school admin may use, and the server
 * refuses everything switched off -- not only the menu. A new admin starts with only the basics; the first admin of a
 * school keeps everything; only the principal can change any of it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Admin access")
class AdminAccessTest {

    /** What a school admin has with every switch off: nothing a switch controls (V65). */
    private static final Set<String> BASICS = Set.of(
            "academics:read", "attendance:mark", "attendance:read", "dashboard:admin", "dashboard:teacher",
            "leave:approve", "leave:request", "notice:read", "school:read", "staff:read", "staff_card:verify",
            "student:read", "timetable:read", "user:read");

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
    @Autowired private AdminAccessRepository rows;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private PortalFixture fixture;
    private SchoolRef school;
    private Long principal;
    private Long admin;
    private Long teacher;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Admin access");
        principal = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow());
        // A school admin added later, as a staff login: no switches, so only the basics.
        admin = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        teacher = fixture.teacher(school, "Sana");
        for (Long id : List.of(principal, admin, teacher)) {
            jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", id);
        }
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    // =====================================================================
    // What the switches cover
    // =====================================================================

    @Test
    @DisplayName("every switch off leaves only the basics; each switch adds exactly its own permissions, never more than the role has")
    void switchesAddTheirOwn() {
        Set<String> role = adminRolePermissions();
        assertThat(AdminFeature.effective(role, Set.of(), FeesLevel.NONE)).containsExactlyInAnyOrderElementsOf(BASICS);

        for (AdminFeature feature : AdminFeature.values()) {
            Set<String> expected = new TreeSet<>(BASICS);
            feature.permissions().stream().filter(role::contains).forEach(expected::add);
            assertThat(AdminFeature.effective(role, Set.of(feature), FeesLevel.NONE))
                    .describedAs("only %s on", feature).containsExactlyInAnyOrderElementsOf(expected);
        }
        assertThat(AdminFeature.effective(role, EnumSet.allOf(AdminFeature.class), FeesLevel.SETUP))
                .describedAs("everything on is the whole school admin role")
                .containsExactlyInAnyOrderElementsOf(role);
    }

    @Test
    @DisplayName("Fees levels build on each other: view, then collect, then change setup")
    void feesLevels() {
        Set<String> role = adminRolePermissions();
        Set<String> view = AdminFeature.effective(role, Set.of(), FeesLevel.VIEW);
        Set<String> collect = AdminFeature.effective(role, Set.of(), FeesLevel.COLLECT);
        Set<String> setup = AdminFeature.effective(role, Set.of(), FeesLevel.SETUP);
        assertThat(view).contains("invoice:read", "dashboard:finance").doesNotContain("fee:collect", "fee:manage");
        assertThat(collect).containsAll(view).contains("fee:collect", "fee:waive", "fee:reverse")
                .doesNotContain("fee:manage", "fee:generate", "invoice:void", "expense:manage");
        assertThat(setup).containsAll(collect).contains("fee:manage", "fee:generate", "invoice:void", "expense:manage",
                "payment_gateway:manage");
    }

    @Test
    @DisplayName("nothing slips in as a basic: every school admin permission is a basic or belongs to a switch")
    void everyPermissionIsPlaced() {
        Set<String> role = adminRolePermissions();
        Set<String> basics = new TreeSet<>(role);
        basics.removeAll(AdminFeature.controlled());
        assertThat(basics)
                .describedAs("A permission the school admin holds that no switch controls is a basic. If this fails, "
                        + "a new permission was added: put it under a switch in AdminFeature, or list it in BASICS "
                        + "here on purpose.")
                .containsExactlyInAnyOrderElementsOf(BASICS);
    }

    // =====================================================================
    // The server refuses what is off
    // =====================================================================

    @Test
    @DisplayName("a new school admin has only the basics: the endpoints of every switch refuse them, the basics work")
    void newAdminStartsWithNothingExtra() throws Exception {
        assertThat(status(admin, get("/api/v1/students"))).as("student list, a basic").isEqualTo(200);
        assertThat(status(admin, post("/api/v1/students").contentType(MediaType.APPLICATION_JSON).content(ADMISSION)))
                .as("admissions").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/fees/heads"))).as("fees view").isEqualTo(403);
        assertThat(status(admin, post("/api/v1/fees/invoices/refresh-overdue"))).as("fees setup").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/payroll/settings"))).as("staff: salary").isEqualTo(403);
        assertThat(status(admin, post("/api/v1/exams/grade-bands/presets/CBSE"))).as("exams").isEqualTo(403);
        assertThat(status(admin, post("/api/v1/document-types").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test paper\"}"))).as("settings").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/settings/id-card-design"))).as("ID card design").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/settings/ai"))).as("AI").isEqualTo(403);
    }

    @Test
    @DisplayName("the principal switches features on, and the very next request is allowed; off again, refused again")
    void principalSwitches() throws Exception {
        change(admin, List.of("ADMISSIONS", "ID_CARDS", "AI"), "VIEW");

        assertThat(status(admin, post("/api/v1/students").contentType(MediaType.APPLICATION_JSON).content(ADMISSION)))
                .as("admissions on").isIn(200, 201);
        assertThat(status(admin, get("/api/v1/settings/id-card-design"))).as("ID card design on").isEqualTo(200);
        assertThat(status(admin, get("/api/v1/settings/ai"))).as("AI on").isEqualTo(200);
        assertThat(status(admin, get("/api/v1/fees/heads"))).as("fees view on").isEqualTo(200);
        assertThat(status(admin, post("/api/v1/fees/invoices/refresh-overdue"))).as("fees setup still off").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/payroll/settings"))).as("staff still off").isEqualTo(403);

        change(admin, List.of("STAFF"), "SETUP");
        assertThat(status(admin, post("/api/v1/students").contentType(MediaType.APPLICATION_JSON).content(ADMISSION)))
                .as("admissions off again").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/settings/ai"))).as("AI off again").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/payroll/settings"))).as("staff on").isEqualTo(200);
        assertThat(status(admin, post("/api/v1/fees/invoices/refresh-overdue"))).as("fees setup on").isNotEqualTo(403);
    }

    @Test
    @DisplayName("what a school admin is shown at sign-in matches what the server allows")
    void signInShowsTheSame() {
        User user = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findByIdWithRolesAndPermissions(admin).orElseThrow()));
        // Sign-in has no school in view yet: the choices are read in a transaction that has it.
        TenantContext.clear();
        assertThat(access.effectivePermissions(user)).containsExactlyInAnyOrderElementsOf(BASICS);

        TenantContext.runAs(school.id(), () -> access.change(userUuid(admin), Set.of(AdminFeature.AI), FeesLevel.NONE));
        TenantContext.clear();
        Set<String> after = access.effectivePermissions(user);
        assertThat(after).contains("ai:configure").doesNotContain("fee:collect", "student:create");
    }

    @Test
    @DisplayName("another role the person holds counts in full: a school admin who is also a teacher keeps the teacher's")
    void otherRolesCountInFull() {
        Long both = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow(),
                roleRepository.findSystemRoleByCode("TEACHER").orElseThrow());
        User user = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findByIdWithRolesAndPermissions(both).orElseThrow()));
        Set<String> permissions = TenantContext.runAs(school.id(), () -> access.effectivePermissions(user));
        assertThat(permissions).contains("homework:post", "marks:enter").doesNotContain("student:create", "fee:collect");
    }

    // =====================================================================
    // Only the principal
    // =====================================================================

    @Test
    @DisplayName("only the principal reaches Admin access: the school admin, a teacher and the Admin themselves are refused")
    void principalOnly() throws Exception {
        assertThat(status(admin, get("/api/v1/admin-access"))).isEqualTo(403);
        assertThat(status(teacher, get("/api/v1/admin-access"))).isEqualTo(403);
        assertThat(status(admin, put("/api/v1/admin-access/" + userUuid(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[\"AI\"],\"fees\":\"SETUP\"}"))).as("an admin cannot switch themselves on").isEqualTo(403);
        assertThat(status(principal, get("/api/v1/admin-access"))).isEqualTo(200);
    }

    @Test
    @DisplayName("the page lists the school's admins and the switches; a bad switch or an unknown admin is refused; changes are recorded")
    void pageAndAudit() throws Exception {
        JsonNode page = json.readTree(body(principal, get("/api/v1/admin-access")));
        assertThat(page.get("switches")).extracting(n -> n.get("id").asText())
                .containsExactly("ADMISSIONS", "STAFF", "EXAMS", "REPORTS", "SETTINGS", "ID_CARDS", "AI");
        assertThat(page.get("feesLevels")).extracting(n -> n.get("id").asText())
                .containsExactly("NONE", "VIEW", "COLLECT", "SETUP");
        List<String> ids = new java.util.ArrayList<>();
        page.get("admins").forEach(a -> ids.add(a.get("id").asText()));
        assertThat(ids).contains(userUuid(admin).toString());
        JsonNode mine = null;
        for (JsonNode a : page.get("admins")) {
            if (a.get("id").asText().equals(userUuid(admin).toString())) {
                mine = a;
            }
        }
        assertThat(mine.get("features")).isEmpty();
        assertThat(mine.get("feesLevel").asText()).isEqualTo("NONE");
        assertThat(mine.get("everything").asBoolean()).isFalse();

        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[\"PAYROLL\"],\"fees\":\"NONE\"}"))).as("an unknown switch").isEqualTo(422);
        assertThat(status(principal, put("/api/v1/admin-access/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[],\"fees\":\"NONE\"}"))).as("an unknown admin").isEqualTo(404);
        // A teacher is not an admin: their access cannot be set here.
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(teacher)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[\"AI\"],\"fees\":\"NONE\"}"))).isEqualTo(404);

        change(admin, List.of("EXAMS"), "COLLECT");
        long recorded = TenantContext.runAs(school.id(), () -> tx.execute(s -> ((Number) jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = ? AND entity_id = ?", Long.class,
                AdminAccessService.ACCESS_CHANGED, userUuid(admin).toString())).longValue()));
        assertThat(recorded).isEqualTo(1);
    }

    @Test
    @DisplayName("the school's first admin keeps everything; existing admins are shown as having everything")
    void firstAdminKeepsEverything() {
        Long first = fixture.adminId(school);
        List<AdminAccessService.AdminView> admins = TenantContext.runAs(school.id(), () -> tx.execute(s -> access.list()));
        assertThat(admins).filteredOn(a -> a.id().equals(userUuid(first))).singleElement()
                .satisfies(a -> {
                    assertThat(a.everything()).isTrue();
                    assertThat(a.feesLevel()).isEqualTo("SETUP");
                });
        assertThat(admins).filteredOn(a -> a.id().equals(userUuid(admin))).singleElement()
                .satisfies(a -> assertThat(a.everything()).isFalse());
    }

    // =====================================================================

    private static final String ADMISSION = """
            {"firstName":"Access","lastName":"Child","dateOfBirth":"2015-06-01",\
            "gender":"FEMALE","admissionDate":"2026-04-01"}""";

    private Set<String> adminRolePermissions() {
        return tx.execute(s -> roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow().getPermissions().stream()
                .map(Permission::getCode).collect(Collectors.toCollection(TreeSet::new)));
    }

    private void change(Long adminId, List<String> features, String fees) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("features", features, "fees", fees));
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(adminId))
                .contentType(MediaType.APPLICATION_JSON).content(body))).isEqualTo(200);
    }

    private UUID userUuid(Long userId) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findById(userId).orElseThrow().getUuid()));
    }

    private int status(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse().getStatus();
    }

    private String body(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse().getContentAsString();
    }

    private String token(Long userId) {
        User user = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findById(userId).orElseThrow()));
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    @SuppressWarnings("unused")
    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }
}
