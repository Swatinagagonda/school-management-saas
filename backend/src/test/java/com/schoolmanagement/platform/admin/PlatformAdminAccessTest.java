package com.schoolmanagement.platform.admin;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.iam.access.AdminAccessService;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.school.SchoolRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Admin access from the Super Admin's side (owner, 2026-11-30): the fallback for a school with no principal. The
 * same choices for one school's admins; only the Super Admin may use it, and the change is recorded as theirs.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Admin access, Super Admin fallback")
class PlatformAdminAccessTest {

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AdminAccessService access;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private SchoolRef school;
    private UUID schoolUuid;
    private Long superAdmin;
    private Long newAdmin;
    private Long principal;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        PortalFixture fixture = new PortalFixture(context);
        school = fixture.school("Fallback");
        schoolUuid = tx.execute(s -> schoolRepository.findById(school.id()).orElseThrow().getUuid());
        newAdmin = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        principal = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow());
        superAdmin = tx.execute(s -> {
            User owner = new User(null, "owner+" + UUID.randomUUID().toString().substring(0, 8) + "@platform.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Super", "Admin");
            owner.addRole(roleRepository.findSystemRoleByCode("SUPER_ADMIN").orElseThrow());
            return userRepository.save(owner).getId();
        });
        for (Long id : List.of(newAdmin, principal, superAdmin)) {
            jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", id);
        }
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("the Super Admin sees a school's admins, switches one's features, and the admin's permissions follow")
    void superAdminSwitches() throws Exception {
        JsonNode page = json.readTree(body(superAdmin, get(path())));
        JsonNode mine = find(page, newAdmin);
        assertThat(mine.get("features")).isEmpty();
        assertThat(page.get("groups")).hasSize(6);
        assertThat(page.get("campuses")).isNotNull();
        assertThat(page.get("noCampus")).isNotNull();

        String change = "{\"features\":[\"STAFF_RECORDS\",\"AI\",\"FEES_COLLECT\"]}";
        assertThat(status(superAdmin, put(path() + "/" + uuid(newAdmin)).contentType(MediaType.APPLICATION_JSON).content(change)))
                .isEqualTo(200);

        User admin = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findByIdWithRolesAndPermissions(newAdmin).orElseThrow()));
        Set<String> permissions = TenantContext.runAs(school.id(), () -> access.effectivePermissions(admin));
        assertThat(permissions).contains("staff:create", "ai:configure", "fee:collect")
                .doesNotContain("student:create", "fee:manage", "exam:manage");
        assertThat(find(json.readTree(body(superAdmin, get(path()))), newAdmin).get("features")).hasSize(3);
    }

    @Test
    @DisplayName("the change is recorded in that school's history, as the Super Admin's")
    void recordedAsTheirs() throws Exception {
        assertThat(status(superAdmin, put(path() + "/" + uuid(newAdmin)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[\"EXAMS\"]}"))).isEqualTo(200);
        // The school's history, read with that school in view.
        Long who = TenantContext.runAs(school.id(), () -> tx.execute(s -> jdbc.queryForObject(
                "SELECT user_id FROM audit_log WHERE action = ? AND entity_id = ?",
                Long.class, AdminAccessService.ACCESS_CHANGED, uuid(newAdmin).toString())));
        assertThat(who).isEqualTo(superAdmin);
    }

    @Test
    @DisplayName("only the Super Admin: the principal and a school admin are refused, and an unknown school or admin is not found")
    void superAdminOnly() throws Exception {
        for (Long who : List.of(principal, newAdmin)) {
            assertThat(status(who, get(path()))).isEqualTo(403);
            assertThat(status(who, put(path() + "/" + uuid(newAdmin)).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"features\":[\"AI\"]}"))).isEqualTo(403);
            assertThat(status(who, put(path() + "/" + uuid(newAdmin) + "/sign-in").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"on\":true}"))).isEqualTo(403);
            assertThat(status(who, post(path()).contentType(MediaType.APPLICATION_JSON).content(addBody("x")))).isEqualTo(403);
        }
        assertThat(status(superAdmin, get("/api/v1/platform/schools/" + UUID.randomUUID() + "/admin-access"))).isEqualTo(404);
        assertThat(status(superAdmin, put(path() + "/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[]}"))).isEqualTo(404);
        // Nothing was changed by the refused calls.
        User admin = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findByIdWithRolesAndPermissions(newAdmin).orElseThrow()));
        assertThat(TenantContext.runAs(school.id(), () -> access.effectivePermissions(admin))).doesNotContain("ai:configure");
    }

    @Test
    @DisplayName("the Super Admin can only reach their own school's admins by that school's id: another school's admin is not found")
    void otherSchoolsAdmin() throws Exception {
        PortalFixture fixture = new PortalFixture(context);
        SchoolRef other = fixture.school("Other fallback");
        Long theirs = fixture.accountWithRoles(other, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        UUID theirUuid = TenantContext.runAs(other.id(), () -> tx.execute(s -> userRepository.findById(theirs).orElseThrow().getUuid()));
        assertThat(status(superAdmin, put(path() + "/" + theirUuid).contentType(MediaType.APPLICATION_JSON)
                .content("{\"features\":[\"AI\"]}"))).as("this school's id, the other school's admin").isEqualTo(404);
    }

    @Test
    @DisplayName("the Super Admin adds an admin to the school (sign-in off) and switches their sign-in on")
    void superAdminAddsAndSwitchesSignIn() throws Exception {
        String reply = mvc.perform(post(path()).header(HttpHeaders.AUTHORIZATION, token(superAdmin))
                .contentType(MediaType.APPLICATION_JSON).content(addBody("fallback"))).andReturn().getResponse().getContentAsString();
        JsonNode added = json.readTree(reply);
        assertThat(added.get("active").asBoolean()).isFalse();
        UUID id = UUID.fromString(added.get("id").asText());
        Long schoolOf = tx.execute(s -> userRepository.findByUuid(id).orElseThrow().getSchoolId());
        assertThat(schoolOf).as("made in that school").isEqualTo(school.id());

        assertThat(status(superAdmin, put(path() + "/" + id + "/sign-in").contentType(MediaType.APPLICATION_JSON)
                .content("{\"on\":true}"))).isEqualTo(200);
        assertThat(find(json.readTree(body(superAdmin, get(path()))), tx.execute(s -> userRepository.findByUuid(id).orElseThrow().getId()))
                .get("active").asBoolean()).isTrue();
    }

    // =====================================================================

    private String addBody(String who) {
        return "{\"firstName\":\"Fall\",\"lastName\":\"Back\",\"email\":\"" + who + "+" + school.id()
                + "@school.test\",\"password\":\"FirstPassword123\"}";
    }

    private String path() {
        return "/api/v1/platform/schools/" + schoolUuid + "/admin-access";
    }

    private JsonNode find(JsonNode page, Long userId) {
        String id = uuid(userId).toString();
        for (JsonNode admin : page.get("admins")) {
            if (admin.get("id").asText().equals(id)) {
                return admin;
            }
        }
        throw new AssertionError("admin not listed: " + id);
    }

    private UUID uuid(Long userId) {
        return tx.execute(s -> userRepository.findById(userId).orElseThrow().getUuid());
    }

    private int status(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse().getStatus();
    }

    private String body(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse().getContentAsString();
    }

    private String token(Long userId) {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }
}
