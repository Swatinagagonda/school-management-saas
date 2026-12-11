package com.schoolmanagement.platform.admin;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.StaffRepository;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * The provider gives a school its principal (owner, 2026-12-07, "a"): the Super Admin adds a school with its
 * principal's email and a password; the principal signs in, must change the password, and is the school's staff;
 * only the principal then gives the Principal or Admin role inside the school.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Super Admin: a school and its principal")
class PlatformPrincipalsTest {

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private StaffRepository staffRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private Long superAdmin;
    private SchoolRef other;
    private Long otherAdmin;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        superAdmin = tx.execute(s -> {
            User owner = new User(null, "owner+" + UUID.randomUUID().toString().substring(0, 8) + "@platform.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Super", "Admin");
            owner.addRole(roleRepository.findSystemRoleByCode("SUPER_ADMIN").orElseThrow());
            return userRepository.save(owner).getId();
        });
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", superAdmin);
        PortalFixture fixture = new PortalFixture(context);
        other = fixture.school("Other");
        otherAdmin = fixture.accountWithRoles(other, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", otherAdmin);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("the Super Admin adds a school with its principal: the principal signs in, must change the password, and has a staff record")
    void addSchool() throws Exception {
        String email = "head+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test";
        JsonNode added = json.readTree(send(superAdmin, post("/api/v1/platform/schools"), schoolBody("Green Valley School", email), 201));
        assertThat(added.get("schoolName").asText()).isEqualTo("Green Valley School");
        assertThat(added.get("principal").get("mustChangePassword").asBoolean()).isTrue();

        // The principal signs in with the email and password the provider gave.
        JsonNode login = json.readTree(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"StartPass12345\"}".formatted(email)))
                .andReturn().getResponse().getContentAsString());
        assertThat(login.toString()).contains("PRINCIPAL");

        UUID schoolId = UUID.fromString(added.get("schoolId").asText());
        Long id = tx.execute(s -> schoolRepository.findByUuid(schoolId).orElseThrow().getId());
        User principal = tx.execute(s -> userRepository.findByUuid(UUID.fromString(added.get("principal").get("id").asText())).orElseThrow());
        boolean hasStaffRecord = Boolean.TRUE.equals(TenantContext.runAs(id, () ->
                tx.execute(s -> staffRepository.findByUserId(principal.getId()).isPresent())));
        assertThat(hasStaffRecord).isTrue();
        assertThat(json.readTree(send(superAdmin, get("/api/v1/platform/schools/" + schoolId + "/principals"), null, 200))).hasSize(1);
    }

    @Test
    @DisplayName("an email already used in that school: the second principal is refused and nothing is added")
    void emailTaken() throws Exception {
        String email = "taken+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test";
        JsonNode added = json.readTree(send(superAdmin, post("/api/v1/platform/schools"), schoolBody("First School", email), 201));
        String path = "/api/v1/platform/schools/" + added.get("schoolId").asText() + "/principals";
        int refused = status(superAdmin, post(path).contentType(MediaType.APPLICATION_JSON).content(principalBody(email)));
        assertThat(refused).isIn(409, 422, 400);
        assertThat(json.readTree(send(superAdmin, get(path), null, 200)).size()).isEqualTo(1);
        // The same person may head another school with the same email: emails are unique per school.
        send(superAdmin, post("/api/v1/platform/schools"), schoolBody("Second School", email), 201);
    }

    @Test
    @DisplayName("the Super Admin resets the principal's password and switches their sign-in off and on")
    void resetAndSignIn() throws Exception {
        String email = "reset+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test";
        JsonNode added = json.readTree(send(superAdmin, post("/api/v1/platform/schools"), schoolBody("Reset School", email), 201));
        String base = "/api/v1/platform/schools/" + added.get("schoolId").asText() + "/principals/" + added.get("principal").get("id").asText();
        assertThat(json.readTree(send(superAdmin, post(base + "/password"), "{\"temporaryPassword\":\"AnotherPass123\"}", 200))
                .get("mustChangePassword").asBoolean()).isTrue();
        assertThat(json.readTree(send(superAdmin, put(base + "/sign-in"), "{\"on\":false}", 200)).get("canSignIn").asBoolean()).isFalse();
        assertThat(json.readTree(send(superAdmin, put(base + "/sign-in"), "{\"on\":true}", 200)).get("canSignIn").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("only the Super Admin: a school admin cannot add a school or a principal")
    void superAdminOnly() throws Exception {
        assertThat(status(otherAdmin, post("/api/v1/platform/schools").contentType(MediaType.APPLICATION_JSON)
                .content(schoolBody("Sneaky School", "sneaky@school.test")))).isEqualTo(403);
        UUID otherUuid = tx.execute(s -> schoolRepository.findById(other.id()).orElseThrow().getUuid());
        assertThat(status(otherAdmin, post("/api/v1/platform/schools/" + otherUuid + "/principals")
                .contentType(MediaType.APPLICATION_JSON).content(principalBody("sneaky2@school.test")))).isEqualTo(403);
    }

    @Test
    @DisplayName("inside a school only the principal gives the Principal or Admin role; an admin still adds a teacher")
    void topRoles() throws Exception {
        UUID otherUuid = tx.execute(s -> schoolRepository.findById(other.id()).orElseThrow().getUuid());
        // The admin of a school with full switches.
        TenantContext.runAs(other.id(), () -> {
            context.getBean(com.schoolmanagement.iam.access.AdminAccessService.class).grantEverything(otherAdmin);
        });
        String admin = staffBody("ADMIN", "SCHOOL_ADMIN");
        assertThat(status(otherAdmin, post("/api/v1/staff").contentType(MediaType.APPLICATION_JSON).content(admin))).isIn(400, 422);
        assertThat(status(otherAdmin, post("/api/v1/staff").contentType(MediaType.APPLICATION_JSON).content(staffBody("TEACHING", "TEACHER"))))
                .isEqualTo(201);
        String roles = body(otherAdmin, get("/api/v1/staff/grantable-roles"));
        assertThat(roles).doesNotContain("\"PRINCIPAL\"", "\"SCHOOL_ADMIN\"").contains("\"TEACHER\"");

        // The principal of that school may.
        JsonNode principal = json.readTree(send(superAdmin, post("/api/v1/platform/schools/" + otherUuid + "/principals"),
                principalBody("p+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test"), 201));
        Long principalId = tx.execute(s -> userRepository.findByUuid(UUID.fromString(principal.get("id").asText())).orElseThrow().getId());
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", principalId);
        assertThat(status(principalId, post("/api/v1/staff").contentType(MediaType.APPLICATION_JSON).content(staffBody("ADMIN", "SCHOOL_ADMIN"))))
                .isEqualTo(201);
    }

    @Test
    @DisplayName("the principal puts up and removes their own photo; it is served as their own; a school admin cannot use it")
    void principalOwnPhoto() throws Exception {
        String email = "photo+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test";
        JsonNode added = json.readTree(send(superAdmin, post("/api/v1/platform/schools"), schoolBody("Photo School", email), 201));
        Long principalId = tx.execute(s -> userRepository.findByUuid(UUID.fromString(added.get("principal").get("id").asText())).orElseThrow().getId());
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", principalId);
        org.springframework.mock.web.MockMultipartFile png = new org.springframework.mock.web.MockMultipartFile(
                "file", "me.png", "image/png", com.schoolmanagement.common.storage.TestImages.png(40, 40));

        assertThat(status(principalId, get("/api/v1/me/photo"))).isEqualTo(204);
        assertThat(status(principalId, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/v1/me/photo").file(png)))
                .isEqualTo(204);
        var served = mvc.perform(get("/api/v1/me/photo").header(HttpHeaders.AUTHORIZATION, token(principalId))).andReturn().getResponse();
        assertThat(served.getStatus()).isEqualTo(200);
        assertThat(served.getContentType()).startsWith("image/");
        assertThat(status(principalId, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/me/photo"))).isEqualTo(204);
        assertThat(status(principalId, get("/api/v1/me/photo"))).isEqualTo(204);

        // Only the principal: an admin sets no photo through it.
        assertThat(status(otherAdmin, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/v1/me/photo").file(png)))
                .isEqualTo(403);
    }

    // =====================================================================

    private static String schoolBody(String name, String email) {
        return "{\"schoolName\":\"%s\",\"principal\":%s}".formatted(name, principalBody(email));
    }

    private static String principalBody(String email) {
        return """
                {"firstName":"Usha","lastName":"Krishnan","gender":"FEMALE","phone":"+919845000111","email":"%s","password":"StartPass12345"}
                """.formatted(email);
    }

    private static String staffBody(String type, String role) {
        String u = UUID.randomUUID().toString().substring(0, 8);
        return """
                {"firstName":"New","lastName":"Person","gender":"FEMALE","phone":"+919845000222","designation":"Office",
                 "staffType":"%s","joiningDate":"2026-04-01",
                 "login":{"email":"%s@school.test","initialPassword":"StartPass12345","roleCode":"%s"}}
                """.formatted(type, "n" + u, role);
    }

    private String send(Long userId, MockHttpServletRequestBuilder request, String content, int expected) throws Exception {
        if (content != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(content);
        }
        var response = mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse();
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(expected);
        return response.getContentAsString();
    }

    private int status(Long userId, org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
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
