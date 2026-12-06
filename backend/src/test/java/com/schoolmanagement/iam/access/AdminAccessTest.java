package com.schoolmanagement.iam.access;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.iam.permission.Permission;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.iam.user.UserStatus;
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
 *
 * <p>Owner, 2026-12-01: smaller switches in groups (Fees is switches of its own), adding an admin, and their sign-in.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Admin access")
class AdminAccessTest {

    /** What a school admin has with every switch off: nothing a switch controls (V65). */
    // Student attendance and approving leave became switches, and sign-in accounts part of Settings (V77, 2026-12-06).
    private static final Set<String> BASICS = Set.of(
            "academics:read", "dashboard:admin", "dashboard:teacher",
            "leave:request", "notice:read", "school:read", "staff:read", "staff_card:verify",
            "student:read", "timetable:read");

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
        assertThat(AdminFeature.effective(role, Set.of())).containsExactlyInAnyOrderElementsOf(BASICS);

        for (AdminFeature feature : AdminFeature.values()) {
            Set<String> expected = new TreeSet<>(BASICS);
            feature.permissions().stream().filter(role::contains).forEach(expected::add);
            assertThat(AdminFeature.effective(role, Set.of(feature)))
                    .describedAs("only %s on", feature).containsExactlyInAnyOrderElementsOf(expected);
        }
        assertThat(AdminFeature.effective(role, EnumSet.allOf(AdminFeature.class)))
                .describedAs("everything on is the whole school admin role")
                .containsExactlyInAnyOrderElementsOf(role);
    }

    @Test
    @DisplayName("the fee switches are separate: collecting is not editing payments, and neither is fee setup")
    void feeSwitches() {
        Set<String> role = adminRolePermissions();
        assertThat(AdminFeature.effective(role, Set.of(AdminFeature.FEES_VIEW)))
                .contains("invoice:read").doesNotContain("fee:collect", "fee:manage", "dashboard:finance");
        // The dashboard's money is Dashboard details (V68), not View fees.
        assertThat(AdminFeature.effective(role, Set.of(AdminFeature.DASHBOARD_FULL)))
                .contains("dashboard:finance").doesNotContain("dashboard:own_collection", "invoice:read");
        assertThat(AdminFeature.effective(role, Set.of(AdminFeature.DASHBOARD_SELF)))
                .contains("dashboard:own_collection").doesNotContain("dashboard:finance");
        assertThat(AdminFeature.effective(role, Set.of(AdminFeature.FEES_COLLECT)))
                .contains("fee:collect", "invoice:read").doesNotContain("fee:waive", "fee:reverse", "fee:manage");
        assertThat(AdminFeature.effective(role, Set.of(AdminFeature.FEES_EDIT_PAYMENTS)))
                .contains("fee:waive", "fee:reverse").doesNotContain("fee:collect", "invoice:void");
        assertThat(AdminFeature.effective(role, Set.of(AdminFeature.FEES_SETUP)))
                .contains("fee:manage", "fee:generate", "invoice:void", "payment_gateway:manage")
                .doesNotContain("expense:manage", "payroll:manage");
    }

    @Test
    @DisplayName("V66 and V68: the smaller switches add up to exactly the old ones, so nobody gained or lost anything")
    void smallerSwitchesAddUpToTheOldOnes() {
        // V68: View fees on also has Full school figures, which carries the dashboard's money.
        assertThat(union(AdminFeature.FEES_VIEW, AdminFeature.DASHBOARD_FULL))
                .containsExactlyInAnyOrder("invoice:read", "dashboard:finance", "report:financial");
        assertThat(union(AdminFeature.FEES_VIEW, AdminFeature.DASHBOARD_FULL, AdminFeature.FEES_COLLECT, AdminFeature.FEES_EDIT_PAYMENTS))
                .containsExactlyInAnyOrder("invoice:read", "dashboard:finance", "report:financial",
                        "fee:collect", "fee:waive", "fee:reverse");
        assertThat(union(AdminFeature.FEES_VIEW, AdminFeature.DASHBOARD_FULL, AdminFeature.FEES_COLLECT,
                AdminFeature.FEES_EDIT_PAYMENTS, AdminFeature.FEES_SETUP, AdminFeature.EXPENSES))
                .containsExactlyInAnyOrder("invoice:read", "dashboard:finance", "report:financial", "fee:collect",
                        "fee:waive", "fee:reverse", "fee:manage", "fee:generate", "invoice:void", "expense:manage",
                        "payment_gateway:manage");
        assertThat(union(AdminFeature.ADMISSIONS, AdminFeature.REMOVE_STUDENTS, AdminFeature.ENQUIRIES))
                .containsExactlyInAnyOrder("student:create", "student:update", "student:delete", "enquiry:manage", "enquiry:read");
        assertThat(union(AdminFeature.STAFF_RECORDS, AdminFeature.STAFF_ATTENDANCE, AdminFeature.STAFF_SALARY))
                .containsExactlyInAnyOrder("staff:create", "staff:update", "staff:delete", "staff_document:manage",
                        "staff_attendance:mark", "staff_attendance:read", "payroll:manage", "payroll:read");
        assertThat(union(AdminFeature.EXAMS, AdminFeature.MARKS, AdminFeature.PUBLISH_RESULTS))
                .containsExactlyInAnyOrder("exam:manage", "marks:enter", "marks:correct", "marks:publish", "result:read");
        assertThat(union(AdminFeature.SETTINGS, AdminFeature.MESSAGES, AdminFeature.TIMETABLE))
                .containsExactlyInAnyOrder("school:configure", "academics:manage", "timetable:manage", "messaging:manage",
                        "notice:manage", "portal:manage", "user:manage", "user:read");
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
        change(admin, List.of("ADMISSIONS", "ID_CARDS", "AI", "FEES_VIEW"));

        assertThat(status(admin, post("/api/v1/students").contentType(MediaType.APPLICATION_JSON).content(ADMISSION)))
                .as("admissions on").isIn(200, 201);
        assertThat(status(admin, get("/api/v1/settings/id-card-design"))).as("ID card design on").isEqualTo(200);
        assertThat(status(admin, get("/api/v1/settings/ai"))).as("AI on").isEqualTo(200);
        assertThat(status(admin, get("/api/v1/fees/heads"))).as("fees view on").isEqualTo(200);
        assertThat(status(admin, post("/api/v1/fees/invoices/refresh-overdue"))).as("fees setup still off").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/payroll/settings"))).as("staff salary still off").isEqualTo(403);

        change(admin, List.of("STAFF_SALARY", "FEES_SETUP"));
        assertThat(status(admin, post("/api/v1/students").contentType(MediaType.APPLICATION_JSON).content(ADMISSION)))
                .as("admissions off again").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/settings/ai"))).as("AI off again").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/payroll/settings"))).as("staff salary on").isEqualTo(200);
        assertThat(status(admin, post("/api/v1/fees/invoices/refresh-overdue"))).as("fees setup on").isNotEqualTo(403);
    }

    @Test
    @DisplayName("what a school admin is shown at sign-in matches what the server allows")
    void signInShowsTheSame() {
        User user = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findByIdWithRolesAndPermissions(admin).orElseThrow()));
        // Sign-in has no school in view yet: the choices are read in a transaction that has it.
        TenantContext.clear();
        assertThat(access.effectivePermissions(user)).containsExactlyInAnyOrderElementsOf(BASICS);

        TenantContext.runAs(school.id(), () -> access.change(userUuid(admin), Set.of(AdminFeature.AI), null));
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
                .content("{\"features\":[\"AI\"]}"))).as("an admin cannot switch themselves on").isEqualTo(403);
        assertThat(status(admin, put("/api/v1/admin-access/" + userUuid(admin) + "/sign-in").contentType(MediaType.APPLICATION_JSON)
                .content("{\"on\":false}"))).as("nor switch sign-in").isEqualTo(403);
        assertThat(status(admin, post("/api/v1/admin-access").contentType(MediaType.APPLICATION_JSON)
                .content(newAdmin("helper")))).as("nor add an admin").isEqualTo(403);
        assertThat(status(admin, post("/api/v1/admin-access/" + userUuid(admin) + "/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"temporaryPassword\":\"BrandNewPass123\"}"))).as("nor reset a password").isEqualTo(403);
        assertThat(status(principal, get("/api/v1/admin-access"))).isEqualTo(200);
    }

    @Test
    @DisplayName("the page lists the school's admins and the switches; a bad switch or an unknown admin is refused; changes are recorded")
    void pageAndAudit() throws Exception {
        JsonNode page = json.readTree(body(principal, get("/api/v1/admin-access")));
        assertThat(page.get("groups")).extracting(n -> n.get("label").asText())
                .containsExactly("General", "Fees & money", "Students", "Staff", "Exams", "School");
        assertThat(page.get("groups").get(0).get("choice").asBoolean()).as("Dashboard details is one dropdown").isTrue();
        List<String> switches = new java.util.ArrayList<>();
        page.get("groups").forEach(g -> g.get("switches").forEach(w -> switches.add(w.get("id").asText())));
        assertThat(switches).hasSize(AdminFeature.values().length).contains("FEES_COLLECT", "STAFF_SALARY", "AI");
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
        assertThat(mine.get("everything").asBoolean()).isFalse();

        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[\"PAYROLL\"]}"))).as("an unknown switch").isEqualTo(422);
        assertThat(status(principal, put("/api/v1/admin-access/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[]}"))).as("an unknown admin").isEqualTo(404);
        // A teacher is not an admin: their access cannot be set here.
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(teacher)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[\"AI\"]}"))).isEqualTo(404);

        change(admin, List.of("EXAMS", "FEES_COLLECT"));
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
                    // Every switch, and Full school figures (not also Self collection: one choice).
                    assertThat(a.features()).hasSize(AdminFeature.everything().size());
                });
        assertThat(admins).filteredOn(a -> a.id().equals(userUuid(admin))).singleElement()
                .satisfies(a -> assertThat(a.everything()).isFalse());
    }

    // =====================================================================
    // Dashboard details (V68): Full school figures, Self collection, No money figures
    // =====================================================================

    @Test
    @DisplayName("No money figures: a new admin's dashboard money is refused, both the school's and their own")
    void dashboardNoMoney() throws Exception {
        assertThat(status(admin, get("/api/v1/dashboard/money"))).isEqualTo(403);
        assertThat(status(admin, get("/api/v1/dashboard/class-fees"))).isEqualTo(403);
        assertThat(status(admin, get("/api/v1/dashboard/my-collection"))).isEqualTo(403);
        // Reports alone is not the dashboard's money.
        change(admin, List.of("REPORTS"));
        assertThat(status(admin, get("/api/v1/dashboard/money"))).isEqualTo(403);
    }

    @Test
    @DisplayName("Full school figures: the school's money on the dashboard, not the own-collection answer; the principal always sees it")
    void dashboardFull() throws Exception {
        change(admin, List.of("DASHBOARD_FULL"));
        assertThat(status(admin, get("/api/v1/dashboard/money"))).isEqualTo(200);
        assertThat(status(admin, get("/api/v1/dashboard/class-fees"))).isEqualTo(200);
        assertThat(status(admin, get("/api/v1/dashboard/my-collection"))).isEqualTo(403);
        assertThat(status(principal, get("/api/v1/dashboard/money"))).as("the principal").isEqualTo(200);
    }

    @Test
    @DisplayName("Self collection: only this admin's own payments, reversals of them taken off; never another admin's")
    void dashboardSelf() throws Exception {
        Long other = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        Long student = fixture.admitted(school, "Payer").id();
        TenantContext.runAs(school.id(), () -> tx.execute(st -> {
            payment(student, "SELF-1", "1000.50", admin, "COMPLETED", null);
            payment(student, "SELF-2", "500.00", other, "COMPLETED", null);
            Long undone = payment(student, "SELF-3", "200.00", admin, "REVERSED", null);
            // Reversed by someone else: still taken off the admin who took it.
            payment(student, "SELF-4", "-200.00", other, "COMPLETED", undone);
            return null;
        }));
        change(admin, List.of("DASHBOARD_SELF"));

        assertThat(status(admin, get("/api/v1/dashboard/money"))).as("not the school's figures").isEqualTo(403);
        assertThat(status(admin, get("/api/v1/dashboard/class-fees"))).isEqualTo(403);
        JsonNode mine = json.readTree(body(admin, get("/api/v1/dashboard/my-collection")));
        assertThat(new java.math.BigDecimal(mine.get("collected").get("year").asText()))
                .as("1000.50 + 200.00 - 200.00; not the other admin's 500.00").isEqualByComparingTo("1000.50");
        assertThat(new java.math.BigDecimal(mine.get("collected").get("today").asText())).isEqualByComparingTo("1000.50");
    }

    @Test
    @DisplayName("Dashboard details is one choice: both on at once is refused; Everything means Full school figures")
    void dashboardOneChoice() throws Exception {
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[\"DASHBOARD_FULL\",\"DASHBOARD_SELF\"]}"))).isEqualTo(422);
        assertThat(AdminFeature.everything()).contains(AdminFeature.DASHBOARD_FULL).doesNotContain(AdminFeature.DASHBOARD_SELF);
    }

    private Long payment(Long student, String receipt, String amount, Long receivedBy, String status, Long reversalOf) {
        return jdbc.queryForObject("""
                        INSERT INTO payments (uuid, school_id, student_id, receipt_number, amount, method, payment_date,
                                              received_by, status, reversal_of_id, created_at, updated_at)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, 'CASH', CURRENT_DATE, ?, ?, ?, NOW(), NOW())
                        RETURNING id""", Long.class,
                school.id(), student, receipt + "-" + school.id(), new java.math.BigDecimal(amount), receivedBy, status, reversalOf);
    }

    // =====================================================================
    // "Admin of" one campus (V69, step 1 of the branch admin plan)
    // =====================================================================

    @Test
    @DisplayName("Admin of: the principal makes an admin a branch admin; the campus is carried with their permissions")
    void adminOfOneCampus() throws Exception {
        UUID north = campus("North");
        String body = "{\"features\":[\"STAFF_RECORDS\"],\"campusId\":\"" + north + "\"}";
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(admin)).contentType(MediaType.APPLICATION_JSON)
                .content(body))).isEqualTo(200);

        JsonNode mine = find(json.readTree(body(principal, get("/api/v1/admin-access"))), admin);
        assertThat(mine.get("campusId").asText()).isEqualTo(north.toString());
        assertThat(mine.get("campusName").asText()).isEqualTo("North");

        User user = TenantContext.runAs(school.id(), () -> tx.execute(st -> userRepository.findByIdWithRolesAndPermissions(admin).orElseThrow()));
        AdminAccessService.Access access = TenantContext.runAs(school.id(), () -> this.access.access(user));
        assertThat(access.campusId()).isNotNull();
        assertThat(access.permissions()).contains("staff:create");
        // At sign-in (no school in view yet), the same campus.
        TenantContext.clear();
        assertThat(this.access.campusUuid(user, this.access.access(user).campusId())).isEqualTo(north);

        // Back to All campuses.
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[\"STAFF_RECORDS\"],\"campusId\":null}"))).isEqualTo(200);
        JsonNode back = find(json.readTree(body(principal, get("/api/v1/admin-access"))), admin).get("campusId");
        assertThat(back == null || back.isNull()).as("All campuses: no campus").isTrue();
    }

    @Test
    @DisplayName("Admin of: Settings and AI are refused for a branch admin, and never count even if a row has them")
    void branchAdminNeverWholeSchool() throws Exception {
        UUID north = campus("North");
        for (String feature : List.of("SETTINGS", "AI")) {
            assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(admin)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"features\":[\"" + feature + "\"],\"campusId\":\"" + north + "\"}")))
                    .as(feature).isEqualTo(422);
        }
        change(admin, List.of("SETTINGS", "AI", "STAFF_RECORDS"));
        // Written straight to the row, around the check: still not counted.
        TenantContext.runAs(school.id(), () -> tx.execute(st -> jdbc.update(
                "UPDATE admin_access SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE user_id = ?", north, admin)));
        User user = TenantContext.runAs(school.id(), () -> tx.execute(st -> userRepository.findByIdWithRolesAndPermissions(admin).orElseThrow()));
        assertThat(TenantContext.runAs(school.id(), () -> access.effectivePermissions(user)))
                .contains("staff:create").doesNotContain("school:configure", "ai:configure");
        assertThat(status(admin, get("/api/v1/settings/ai"))).isEqualTo(403);
    }

    @Test
    @DisplayName("Admin of: another school's campus, or a closed one, is not found; the page lists the open campuses and who has no campus")
    void adminOfChoices() throws Exception {
        UUID north = campus("North");
        UUID closed = campus("Closed");
        TenantContext.runAs(school.id(), () -> tx.execute(st -> jdbc.update("UPDATE campuses SET is_active = FALSE WHERE uuid = ?", closed)));
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[],\"campusId\":\"" + closed + "\"}"))).as("closed").isEqualTo(404);
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(admin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[],\"campusId\":\"" + UUID.randomUUID() + "\"}"))).as("unknown").isEqualTo(404);

        fixture.admitted(school, "Nowhere");
        JsonNode page = json.readTree(body(principal, get("/api/v1/admin-access")));
        List<String> names = new java.util.ArrayList<>();
        page.get("campuses").forEach(c -> names.add(c.get("name").asText()));
        assertThat(names).contains("North").doesNotContain("Closed");
        assertThat(page.get("wholeSchool")).extracting(JsonNode::asText).containsExactly("AI", "SETTINGS");
        assertThat(page.get("noCampus").get("students").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(north).isNotNull();
    }

    @Test
    @DisplayName("Add admin with Admin of: the new admin is a branch admin from the start, with nothing else on")
    void addBranchAdmin() throws Exception {
        UUID north = campus("North");
        String reply = mvc.perform(post("/api/v1/admin-access").header(HttpHeaders.AUTHORIZATION, token(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Branch\",\"lastName\":\"Admin\",\"email\":\"branch+" + school.id()
                                + "@school.test\",\"password\":\"FirstPassword123\",\"campusId\":\"" + north + "\"}"))
                .andReturn().getResponse().getContentAsString();
        JsonNode added = json.readTree(reply);
        assertThat(added.get("campusName")).as(reply).isNotNull();
        assertThat(added.get("campusName").asText()).isEqualTo("North");
        assertThat(added.get("features")).isEmpty();
        assertThat(added.get("active").asBoolean()).isFalse();
    }

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        TenantContext.runAs(school.id(), () -> tx.execute(st -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, school.id(), name, (name.substring(0, Math.min(4, name.length())) + id.toString().substring(0, 6)).toUpperCase())));
        return id;
    }

    private JsonNode find(JsonNode page, Long userId) {
        for (JsonNode a : page.get("admins")) {
            if (a.get("id").asText().equals(userUuid(userId).toString())) {
                return a;
            }
        }
        throw new AssertionError("admin not listed");
    }

    // =====================================================================
    // Adding an admin, and their sign-in (2026-12-01)
    // =====================================================================

    @Test
    @DisplayName("the principal adds an admin: sign-in off, nothing extra on, a password to change, recorded")
    void principalAddsAnAdmin() throws Exception {
        String reply = mvc.perform(post("/api/v1/admin-access").header(HttpHeaders.AUTHORIZATION, token(principal))
                        .contentType(MediaType.APPLICATION_JSON).content(newAdmin("office")))
                .andReturn().getResponse().getContentAsString();
        JsonNode added = json.readTree(reply);
        assertThat(added.get("name").asText()).isEqualTo("Bilal Office");
        assertThat(added.get("phone").asText()).isEqualTo("9876543210");
        assertThat(added.get("active").asBoolean()).as("sign-in starts off").isFalse();
        assertThat(added.get("features")).as("nothing extra on").isEmpty();

        UUID id = UUID.fromString(added.get("id").asText());
        User user = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findByUuid(id).orElseThrow()));
        assertThat(user.getSchoolId()).isEqualTo(school.id());
        assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);
        assertThat(user.isMustChangePassword()).as("the principal's password is changed at first sign-in").isTrue();
        assertThat(user.roleCodes()).containsExactly("SCHOOL_ADMIN");
        assertThat(recorded(AdminAccounts.ADMIN_ADDED, id)).isEqualTo(1);

        assertThat(status(principal, post("/api/v1/admin-access").contentType(MediaType.APPLICATION_JSON)
                .content(newAdmin("office")))).as("the same email twice").isEqualTo(409);
        assertThat(status(principal, post("/api/v1/admin-access").contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"No\",\"lastName\":\"Password\",\"email\":\"np@school.test\",\"password\":\"short\"}")))
                .as("a short password").isEqualTo(400);

        String oneWord = mvc.perform(post("/api/v1/admin-access").header(HttpHeaders.AUTHORIZATION, token(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Bilal\",\"lastName\":\"\",\"email\":\"one+" + school.id()
                                + "@school.test\",\"password\":\"FirstPassword123\"}"))
                .andReturn().getResponse().getContentAsString();
        assertThat(json.readTree(oneWord).get("name").asText()).as("a one-word name").isEqualTo("Bilal");
    }

    @Test
    @DisplayName("V67: the principal sets an admin's photo; it is listed, served, shown in their own top bar, and a non-image is refused")
    void adminPhoto() throws Exception {
        org.springframework.mock.web.MockMultipartFile png = new org.springframework.mock.web.MockMultipartFile(
                "file", "me.png", "image/png", tinyPng());
        String reply = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/v1/admin-access/" + userUuid(admin) + "/photo").file(png)
                        .header(HttpHeaders.AUTHORIZATION, token(principal)))
                .andReturn().getResponse().getContentAsString();
        String photoUrl = json.readTree(reply).get("photoUrl").asText();
        assertThat(photoUrl).startsWith("/admin-access/" + userUuid(admin) + "/photo");

        org.springframework.mock.web.MockHttpServletResponse served = mvc.perform(
                get("/api/v1/admin-access/" + userUuid(admin) + "/photo").header(HttpHeaders.AUTHORIZATION, token(principal)))
                .andReturn().getResponse();
        assertThat(served.getStatus()).isEqualTo(200);
        assertThat(served.getContentType()).startsWith("image/");
        // The admin has no staff record: their own top bar shows this photo.
        assertThat(mvc.perform(get("/api/v1/me/photo").header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        org.springframework.mock.web.MockMultipartFile text = new org.springframework.mock.web.MockMultipartFile(
                "file", "notes.png", "image/png", "not a picture".getBytes());
        assertThat(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/v1/admin-access/" + userUuid(admin) + "/photo").file(text)
                        .header(HttpHeaders.AUTHORIZATION, token(principal)))
                .andReturn().getResponse().getStatus()).as("not an image").isIn(400, 422);
        assertThat(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/v1/admin-access/" + userUuid(admin) + "/photo").file(png)
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andReturn().getResponse().getStatus()).as("the admin themselves").isEqualTo(403);
    }

    private static byte[] tinyPng() throws java.io.IOException {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(40, 40, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    @Test
    @DisplayName("the lock button: the principal gives an admin a new password; they must change it, are signed out, and it is recorded")
    void principalResetsAPassword() throws Exception {
        String bearer = token(admin);
        assertThat(status(principal, post("/api/v1/admin-access/" + userUuid(admin) + "/password")
                .contentType(MediaType.APPLICATION_JSON).content("{\"temporaryPassword\":\"BrandNewPass123\"}"))).isEqualTo(200);
        User after = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findById(admin).orElseThrow()));
        assertThat(after.isMustChangePassword()).isTrue();
        assertThat(recorded(AdminAccounts.PASSWORD_RESET, userUuid(admin))).isEqualTo(1);
        assertThat(mvc.perform(get("/api/v1/students").header(HttpHeaders.AUTHORIZATION, bearer))
                .andReturn().getResponse().getStatus()).as("must change the password before anything else").isNotEqualTo(200);

        assertThat(status(principal, post("/api/v1/admin-access/" + userUuid(admin) + "/password")
                .contentType(MediaType.APPLICATION_JSON).content("{\"temporaryPassword\":\"short\"}"))).isEqualTo(400);
        assertThat(status(principal, post("/api/v1/admin-access/" + userUuid(teacher) + "/password")
                .contentType(MediaType.APPLICATION_JSON).content("{\"temporaryPassword\":\"BrandNewPass123\"}")))
                .as("a teacher is not an admin").isEqualTo(404);
    }

    @Test
    @DisplayName("the principal switches an admin's sign-in off and on; off is recorded and refuses their next request")
    void principalSwitchesSignIn() throws Exception {
        change(admin, List.of("AI"));
        String bearer = token(admin);
        signIn(admin, false);
        User off = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findById(admin).orElseThrow()));
        assertThat(off.getStatus()).isEqualTo(UserStatus.SUSPENDED);
        assertThat(mvc.perform(get("/api/v1/students").header(HttpHeaders.AUTHORIZATION, bearer))
                .andReturn().getResponse().getStatus()).as("signed out").isIn(401, 403);

        signIn(admin, true);
        User on = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findById(admin).orElseThrow()));
        assertThat(on.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(recorded(AdminAccounts.SIGN_IN_CHANGED, userUuid(admin))).isEqualTo(2);
        // A teacher is not an admin: their sign-in is not switched here.
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(teacher) + "/sign-in")
                .contentType(MediaType.APPLICATION_JSON).content("{\"on\":false}"))).isEqualTo(404);
    }

    // =====================================================================

    private static final String ADMISSION = """
            {"firstName":"Access","lastName":"Child","dateOfBirth":"2015-06-01",\
            "gender":"FEMALE","admissionDate":"2026-04-01"}""";

    private Set<String> adminRolePermissions() {
        return tx.execute(s -> roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow().getPermissions().stream()
                .map(Permission::getCode).collect(Collectors.toCollection(TreeSet::new)));
    }

    private static Set<String> union(AdminFeature... features) {
        Set<String> all = new TreeSet<>();
        for (AdminFeature feature : features) {
            all.addAll(feature.permissions());
        }
        return all;
    }

    private String newAdmin(String who) {
        return "{\"firstName\":\"Bilal\",\"lastName\":\"Office\",\"email\":\"" + who + "+" + school.id()
                + "@school.test\",\"phone\":\"9876543210\",\"password\":\"FirstPassword123\"}";
    }

    private void signIn(Long adminId, boolean on) throws Exception {
        assertThat(status(principal, put("/api/v1/admin-access/" + userUuid(adminId) + "/sign-in")
                .contentType(MediaType.APPLICATION_JSON).content("{\"on\":" + on + "}"))).isEqualTo(200);
    }

    private long recorded(String action, UUID entity) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> ((Number) jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = ? AND entity_id = ?", Long.class,
                action, entity.toString())).longValue()));
    }

    private void change(Long adminId, List<String> features) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("features", features));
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
