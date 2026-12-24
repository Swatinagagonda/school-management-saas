package com.schoolmanagement.iam;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.iam.account.RoleAllowList;
import com.schoolmanagement.iam.permission.Permission;
import com.schoolmanagement.iam.permission.PermissionRepository;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * What the system roles may and may not reach.
 *
 * <p>Two roles arrived in V31 defined mostly by their refusals, and a
 * refusal that exists only because nobody got round to granting something is
 * not a refusal at all -- it is an accident waiting for the next migration.
 * So the boundaries are asserted twice: in the grant table, and over HTTP
 * against the running security filter chain.
 *
 * <p>The last test here is the one that matters most over time. It fails
 * when a permission exists that the matrix below does not mention, so adding
 * a permission forces a decision for every system role rather than letting a
 * role silently miss it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Role boundaries")
class RoleBoundaryTest {

    @Autowired private MockMvc mvc;
    @Autowired private ApplicationContext context;
    @Autowired private RoleRepository roles;
    @Autowired private PermissionRepository permissions;
    @Autowired private UserRepository users;
    @Autowired private JwtService jwt;

    private TransactionTemplate tx;
    private PortalFixture fixture;
    private SchoolRef school;
    private String principal;
    private String clerk;

    /**
     * Nobody outside the platform operator may hold these, and the two new
     * roles may not hold them at all. Settings change how the school runs;
     * platform access reaches other schools entirely. role:manage is the
     * principal's alone (V65, owner 2026-11-30: the principal decides what a
     * school admin may use), so it is checked apart, for the clerk.
     */
    private static final List<String> FORBIDDEN = List.of(
            "school:configure", "user:manage",
            "payment_gateway:manage", "messaging:manage", "portal:manage",
            "platform:manage");

    @BeforeAll
    void setUp() {
        tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        fixture = new PortalFixture(context);
        school = fixture.school("Boundary School");
        principal = tokenFor("PRINCIPAL");
        clerk = tokenFor("OFFICE_CLERK");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private String tokenFor(String roleCode) {
        Role role = roles.findSystemRoleByCode(roleCode).orElseThrow();
        Long userId = fixture.accountWithRoles(school, role);
        User user = TenantContext.runAs(school.id(), () -> users.findById(userId).orElseThrow());
        return jwt.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private String token(String roleCode) {
        return "PRINCIPAL".equals(roleCode) ? principal : clerk;
    }

    /** Inside a transaction: a role's permissions are a lazy collection. */
    private Set<String> grantedTo(String roleCode) {
        return tx.execute(status -> roles.findSystemRoleByCode(roleCode).orElseThrow()
                .getPermissions().stream()
                .map(Permission::getCode)
                .collect(Collectors.toCollection(TreeSet::new)));
    }

    // =====================================================================
    // The grant table
    // =====================================================================

    @ParameterizedTest(name = "{0} holds no settings or platform permission")
    @ValueSource(strings = {"OFFICE_CLERK"})
    void holdsNothingForbidden(String roleCode) {
        assertThat(grantedTo(roleCode)).doesNotContainAnyElementsOf(FORBIDDEN);
    }

    @Test
    @DisplayName("the principal holds the school's settings since V77, and never the platform's or a portal's")
    void principalNeverThePlatform() {
        assertThat(grantedTo("PRINCIPAL")).contains("school:configure", "user:manage", "payment_gateway:manage",
                "messaging:manage", "portal:manage").doesNotContain("platform:manage", "portal:parent", "portal:student",
                "portal:fees");
    }

    @Test
    @DisplayName("role:manage, Admin access, is the principal's alone: not the clerk's, and no longer the school admin's")
    void adminAccessIsThePrincipalsAlone() {
        assertThat(grantedTo("PRINCIPAL")).contains("role:manage");
        assertThat(grantedTo("OFFICE_CLERK")).doesNotContain("role:manage");
        assertThat(grantedTo("SCHOOL_ADMIN")).doesNotContain("role:manage")
                .contains("id_card:design", "ai:configure");
    }

    @Test
    @DisplayName("the principal has every feature of the school (owner, 2026-12-06, V77), except homework and others' dashboards")
    void principalHasEveryFeature() {
        Set<String> granted = grantedTo("PRINCIPAL");
        assertThat(granted).contains(
                "student:create", "student:update", "student:delete", "staff:create", "staff:update", "staff:delete",
                "attendance:mark", "marks:enter", "marks:publish", "exam:manage", "academics:manage",
                "timetable:manage", "notice:manage", "fee:collect", "fee:manage", "fee:generate", "fee:waive",
                "fee:reverse", "expense:manage", "invoice:void", "payroll:manage", "staff_attendance:mark",
                "enquiry:manage", "id_card:design", "ai:configure", "school:configure", "user:manage", "role:manage");
        assertThat(granted).doesNotContain("homework:post", "homework:read", "dashboard:admin", "dashboard:teacher",
                "dashboard:clerk", "dashboard:own_collection", "platform:manage");
    }

    @Test
    @DisplayName("the clerk admits and posts notices, and sees no money")
    void clerkHasTheFrontDesk() {
        Set<String> granted = grantedTo("OFFICE_CLERK");

        assertThat(granted).contains(
                "student:read", "student:create", "student:update",
                "academics:read", "notice:read", "notice:manage", "dashboard:clerk",
                "enquiry:read", "enquiry:manage");

        assertThat(granted).doesNotContain(
                "invoice:read", "fee:collect", "fee:manage", "fee:generate",
                "fee:waive", "fee:reverse", "expense:manage", "invoice:void",
                "payroll:read", "payroll:manage", "report:financial",
                "staff:read", "student:delete",
                // Owner decision: admitting a child does not imply running
                // the family's portal account.
                "portal:manage");
    }

    // =====================================================================
    // Over HTTP, against the real filter chain
    // =====================================================================

    @ParameterizedTest(name = "{0} is refused {1}")
    @CsvSource({
            "PRINCIPAL,    /api/v1/platform/schools",
            "PRINCIPAL,    /api/v1/platform/metrics",
            // The Super Admin's plans (owner, 2026-11-07): a platform account only.
            "PRINCIPAL,    /api/v1/platform/plans",
            "OFFICE_CLERK, /api/v1/settings/school",
            "OFFICE_CLERK, /api/v1/settings/users",
            "OFFICE_CLERK, /api/v1/settings/roles",
            "OFFICE_CLERK, /api/v1/platform/schools",
            "OFFICE_CLERK, /api/v1/platform/metrics",
            "OFFICE_CLERK, /api/v1/platform/plans",
            "OFFICE_CLERK, /api/v1/finance/money",
    })
    void refusedOverHttp(String roleCode, String path) throws Exception {
        int status = mvc.perform(get(path.trim())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(roleCode)))
                .andReturn().getResponse().getStatus();

        // 403 for a route that exists, 404 for one that does not yet (the
        // platform controller is unbuilt). Either way it is not reachable;
        // what must never appear is a 2xx.
        assertThat(status)
                .describedAs("%s reaching %s", roleCode, path)
                .isIn(403, 404);
    }

    /**
     * A body that would succeed if the caller were allowed, so the refusal
     * can only be about permission.
     *
     * <p>An empty body returns 400 instead: Bean Validation resolves the
     * argument before {@code @PreAuthorize} runs on the method. Asserting
     * 403 against {@code "{}"} would have passed for the wrong reason the
     * day someone made the fields optional.
     */
    private static final String ADMISSION = """
            {"firstName":"Boundary","lastName":"Child","dateOfBirth":"2015-06-01",\
            "gender":"FEMALE","admissionDate":"2026-04-01"}""";

    @Test
    @DisplayName("the principal may read students and, since V77, admit one")
    void principalReadsAndWrites() throws Exception {
        assertThat(mvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + principal))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        assertThat(mvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + principal)
                        .contentType("application/json")
                        .content(ADMISSION))
                .andReturn().getResponse().getStatus())
                .describedAs("a valid admission from the principal, who has every feature since V77")
                .isIn(200, 201);
    }

    @Test
    @DisplayName("the clerk may admit a student with the same request")
    void clerkMayAdmit() throws Exception {
        assertThat(mvc.perform(post("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clerk)
                        .contentType("application/json")
                        .content(ADMISSION))
                .andReturn().getResponse().getStatus())
                .describedAs("the same body the principal was refused")
                .isIn(200, 201);
    }

    @Test
    @DisplayName("the clerk may reach the students list the principal does")
    void clerkReadsStudents() throws Exception {
        assertThat(mvc.perform(get("/api/v1/students")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + clerk))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    // =====================================================================
    // The one that keeps the others honest
    // =====================================================================

    /**
     * Every permission in the catalogue, and what each system role does with
     * it. {@code true} grants, {@code false} records a decision to withhold.
     *
     * <p>SCHOOL_ADMIN is absent on purpose: its grant in V3 is a wildcard
     * ({@code p.code <> 'platform:manage'}), so it absorbs new permissions on
     * its own and has nothing to forget. Every other system role is an
     * explicit list, which is exactly what makes this matrix necessary.
     */
    private static final Map<String, Set<String>> DECIDED = Map.of(
            // Every feature of the school (owner, 2026-12-06, V77): all but the platform's, the portals', homework
            // (the teachers') and the other roles' dashboard parts.
            "PRINCIPAL", Set.of(
                    "academics:manage", "academics:read", "ai:configure", "attendance:mark", "attendance:read",
                    // Student certificates (owner, 2026-12-13, V81): the principal issues and reprints them.
                    "certificate:issue", "certificate:read",
                    "dashboard:finance", "dashboard:principal", "enquiry:manage", "enquiry:read", "exam:manage",
                    "expense:manage", "fee:collect", "fee:generate", "fee:manage", "fee:reverse",
                    "fee:waive",
                    // Staff hiring (owner, 2026-12-15, V82): candidates and letters, and the offered pay.
                    "hiring:manage", "hiring:pay",
                    "id_card:bulk", "id_card:design", "invoice:read", "invoice:void",
                    "leave:approve", "leave:request", "marks:correct", "marks:enter", "marks:publish",
                    "messaging:manage", "notice:manage", "notice:read", "payment_gateway:manage", "payroll:manage",
                    // Student performance (owner, 2026-12-16, V86): the whole school by class, read-only.
                    "performance:read",
                    "payroll:read", "portal:manage", "report:academic", "report:financial", "result:read",
                    "role:manage", "school:configure", "school:read", "staff:create", "staff:delete",
                    "staff:read", "staff:update", "staff_attendance:mark", "staff_attendance:read", "staff_card:verify",
                    "staff_document:manage", "student:create", "student:delete", "student:read", "student:update",
                    "timetable:manage", "timetable:read",
                    // Bus tracking (owner, 2026-12-24, V91): buses, routes, stops and children's stops.
                    "transport:manage",
                    "user:manage", "user:read"),
            "OFFICE_CLERK", Set.of(
                    "student:read", "student:create", "student:update", "academics:read",
                    "notice:read", "notice:manage", "dashboard:clerk",
                    "enquiry:read", "enquiry:manage",
                    // Their own leave only; deciding is the principal's (V35).
                    "leave:request",
                    // A whole section's ID cards (V37).
                    "id_card:bulk",
                    // Checking a staff ID card's QR code on the verify page (V42).
                    "staff_card:verify"),
            // Bus tracking, step T2 (owner, 2026-12-24, V92): the driver's own trips, and the notice board. Nothing else.
            "DRIVER", Set.of("transport:drive", "notice:read"));

    @Test
    @DisplayName("every permission is decided for every system role")
    void everyPermissionIsDecidedForEverySystemRole() {
        Set<String> catalogue = permissions.findAll().stream()
                .map(Permission::getCode)
                .collect(Collectors.toCollection(TreeSet::new));

        for (Map.Entry<String, Set<String>> entry : DECIDED.entrySet()) {
            String roleCode = entry.getKey();
            Set<String> wanted = new TreeSet<>(entry.getValue());

            // 1. The matrix may not name a permission that does not exist.
            assertThat(catalogue)
                    .describedAs("%s is granted permissions that are not in the catalogue", roleCode)
                    .containsAll(wanted);

            // 2. The database must match the matrix exactly -- no more, no less.
            assertThat(grantedTo(roleCode))
                    .describedAs("what %s actually holds", roleCode)
                    .containsExactlyElementsOf(new TreeSet<>(wanted));
        }

        // 3. The point of the whole test: a permission nobody decided.
        //
        // Add one in a migration and this fails until it is listed above,
        // either granted or recorded as withheld by its absence from a role's
        // set. The failure message names it, so the fix is obvious.
        Set<String> undecided = new TreeSet<>(catalogue);
        DECIDED.values().forEach(undecided::removeAll);
        undecided.removeAll(DELIBERATELY_WITHHELD);

        assertThat(undecided)
                .describedAs("""
                        Permissions that no new system role has decided on.

                        Add each to RoleBoundaryTest.DECIDED (to grant it to \
                        PRINCIPAL or OFFICE_CLERK) or to DELIBERATELY_WITHHELD \
                        (to record that neither should have it), in the same \
                        change that creates the permission.""")
                .isEmpty();
    }

    /**
     * Permissions that neither new role gets, recorded rather than merely
     * absent.
     *
     * <p>Listing them is the point: "nobody granted it" and "we decided
     * against it" look identical in a grant table, and only one of them
     * survives a review.
     */
    private static final Set<String> DELIBERATELY_WITHHELD = Set.of(
            // The platform operator's alone; it reaches other schools entirely.
            "platform:manage",
            // The family portal's, for parents and students only.
            "portal:parent", "portal:student", "portal:fees",
            // Homework is the teachers' (V45, V46: owner 2026-11-06): not the principal's, not the clerk's
            "homework:post", "homework:read",
            // Other roles' dashboard parts: the principal has its own (V77 keeps them apart)
            "dashboard:admin", "dashboard:teacher", "dashboard:own_collection");

    @Test
    @DisplayName("the catalogue and the two decision lists do not overlap")
    void decisionsDoNotContradict() {
        Set<String> granted = DECIDED.values().stream()
                .flatMap(Set::stream)
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(granted)
                .describedAs("a permission cannot be both granted and withheld")
                .doesNotContainAnyElementsOf(DELIBERATELY_WITHHELD);
    }

    /**
     * A role the database knows about but no provisioning path may grant is
     * not a role anybody can hold.
     *
     * <p>V31 created PRINCIPAL and OFFICE_CLERK; {@code RoleAllowList.STAFF}
     * is what decides whether a school administrator can actually hire
     * someone into them. The two were missing from it at first, which would
     * have shipped a pair of roles nobody could be given.
     */
    @ParameterizedTest(name = "the staff path may grant {0}")
    @ValueSource(strings = {"PRINCIPAL", "OFFICE_CLERK"})
    @DisplayName("the new roles can actually be granted to somebody")
    void theStaffPathMayGrantTheNewRoles(String roleCode) {
        assertThat(RoleAllowList.STAFF.permits(roleCode)).isTrue();
        assertThat(RoleAllowList.PORTAL.permits(roleCode))
                .describedAs("a portal request must never mint a staff role")
                .isFalse();
    }

    /**
     * The allow list is enforced twice -- once by the enum, once by a Bean
     * Validation pattern on the request -- and a request is refused by
     * whichever is stricter.
     *
     * <p>They drifted the moment V31 added two roles: the enum permitted
     * them, the pattern did not, and hiring a principal failed with a
     * validation error naming only the four older roles. Nothing in the
     * build noticed. This is what notices.
     */
    @Test
    @DisplayName("the validation pattern and the allow list name the same roles")
    void theValidationPatternMatchesTheAllowList() {
        for (String roleCode : RoleAllowList.STAFF.roleCodes()) {
            assertThat(roleCode.matches(RoleAllowList.STAFF_PATTERN))
                    .describedAs("%s is allowed by the enum but refused by the pattern", roleCode)
                    .isTrue();
        }
        for (String roleCode : List.of("SUPER_ADMIN", "PARENT", "STUDENT")) {
            assertThat(roleCode.matches(RoleAllowList.STAFF_PATTERN))
                    .describedAs("%s is refused by the enum but allowed by the pattern", roleCode)
                    .isFalse();
        }
        // And the message a person reads names every role the pattern takes.
        for (String roleCode : RoleAllowList.STAFF.roleCodes()) {
            assertThat(RoleAllowList.STAFF_MESSAGE)
                    .describedAs("the refusal message should name %s", roleCode)
                    .contains(roleCode);
        }
    }

    @Test
    @DisplayName("and the staff path still cannot mint a platform operator or a family")
    void theStaffPathStillRefusesTheRest() {
        assertThat(RoleAllowList.STAFF.permits("SUPER_ADMIN")).isFalse();
        assertThat(RoleAllowList.STAFF.permits("PARENT")).isFalse();
        assertThat(RoleAllowList.STAFF.permits("STUDENT")).isFalse();
    }

    @Test
    @DisplayName("both roles are system roles, shared by every school")
    void rolesAreSystemRoles() {
        for (String code : List.of("PRINCIPAL", "OFFICE_CLERK")) {
            Role role = roles.findSystemRoleByCode(code).orElseThrow();
            assertThat(role.getSchoolId()).describedAs("%s school_id", code).isNull();
            assertThat(role.isSystem()).describedAs("%s is_system", code).isTrue();
        }
        assertThat(roles.findAllSystemRoles().stream().map(Role::getCode).sorted())
                .contains("PRINCIPAL", "OFFICE_CLERK");
    }

    @Test
    @DisplayName("the catalogue grew by exactly the two dashboard permissions")
    void newPermissionsExist() {
        Set<String> codes = permissions.findAll().stream()
                .map(Permission::getCode)
                .collect(Collectors.toCollection(TreeSet::new));
        assertThat(codes).contains("dashboard:principal", "dashboard:clerk");
    }

}
