package com.schoolmanagement.iam.access;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Access by role (owner, 2026-12-06, V77): the principal has every feature of the school; general staff no longer
 * read students' records; student attendance and approving leave are switches the principal gives a school admin,
 * off for a new admin. Every feature an admin has not been given is refused by the server.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Access by role (V77)")
class AccessByRoleTest {

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private PortalFixture fixture;
    private SchoolRef school;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Access by role");
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("the Principal role has every school permission; not the platform's, the portals', homework or others' dashboards")
    void principalHasEverything() {
        List<String> all = jdbc.queryForList("SELECT code FROM permissions", String.class);
        Set<String> principal = codes("PRINCIPAL");
        for (String code : all) {
            boolean outside = code.equals("platform:manage") || code.equals("portal:parent") || code.equals("portal:student")
                    || code.equals("portal:fees") || code.startsWith("homework:") || code.equals("dashboard:admin")
                    || code.equals("dashboard:teacher") || code.equals("dashboard:clerk") || code.equals("dashboard:own_collection");
            assertThat(principal.contains(code)).as(code).isEqualTo(!outside);
        }
    }

    @Test
    @DisplayName("a principal opens what used to be refused: ID card design, AI settings, fee setup, Admin access")
    void principalOpensEverything() throws Exception {
        Long principal = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        for (String path : List.of("/api/v1/settings/id-card-design", "/api/v1/settings/id-card-design/styles",
                "/api/v1/settings/ai", "/api/v1/admin-access", "/api/v1/leave/requests")) {
            assertThat(status(principal, get(path))).as(path).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("general staff no longer read students' records; teachers still do")
    void staffNoStudents() throws Exception {
        Long staff = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("STAFF").orElseThrow()));
        assertThat(status(staff, get("/api/v1/students"))).isEqualTo(403);
        assertThat(codes("STAFF")).doesNotContain("student:read");
        assertThat(codes("TEACHER")).contains("student:read");
    }

    @Test
    @DisplayName("a new admin starts with student attendance and approving leave off, refused by the server; switched on, allowed")
    void adminSwitches() throws Exception {
        Long admin = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        assertThat(status(admin, get("/api/v1/leave/requests"))).isEqualTo(403);
        assertThat(status(admin, get("/api/v1/attendance/sections"))).isEqualTo(403);
        Set<String> none = TenantContext.runAs(school.id(), () -> tx.execute(s ->
                access.effectivePermissions(userRepository.findById(admin).orElseThrow())));
        assertThat(none).doesNotContain("attendance:mark", "attendance:read", "leave:approve", "user:read")
                .contains("student:read", "staff:read", "notice:read", "staff_card:verify");

        TenantContext.runAs(school.id(), () -> tx.execute(s -> {
            context.getBean(AdminAccessRepository.class).save(new AdminAccess(admin,
                    EnumSet.of(AdminFeature.STUDENT_ATTENDANCE, AdminFeature.APPROVE_LEAVE)));
            return null;
        }));
        assertThat(status(admin, get("/api/v1/leave/requests"))).isEqualTo(200);
        assertThat(status(admin, get("/api/v1/attendance/sections"))).isEqualTo(200);
    }

    @Test
    @DisplayName("the switches: the two new ones are in their groups; sign-in accounts are part of Settings")
    void switches() {
        assertThat(AdminFeature.STUDENT_ATTENDANCE.group()).isEqualTo(AdminFeature.Group.STUDENTS);
        assertThat(AdminFeature.APPROVE_LEAVE.group()).isEqualTo(AdminFeature.Group.STAFF);
        assertThat(AdminFeature.SETTINGS.permissions()).contains("user:read", "user:manage");
        assertThat(AdminFeature.controlled()).contains("attendance:mark", "leave:approve", "user:read");
    }

    // =====================================================================

    /** A role's permissions are a lazy collection: read inside a transaction. */
    private Set<String> codes(String role) {
        return tx.execute(st -> Set.copyOf(roleRepository.findSystemRoleByCode(role).orElseThrow().permissionCodes()));
    }

    private Long ready(Long userId) {
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", userId);
        return userId;
    }

    private int status(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse().getStatus();
    }
}
