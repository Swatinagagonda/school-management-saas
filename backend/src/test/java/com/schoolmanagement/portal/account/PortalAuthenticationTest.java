package com.schoolmanagement.portal.account;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.people.student.dto.UpdateStudentStatusRequest;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Portal accounts over HTTP: real logins, real tokens, the full filter chain.
 *
 * <p>Every request here passes through the JWT filter, the password-change
 * filter, the tenant filter and method security exactly as it would in
 * production, so these tests prove the order those run in as well as what
 * each one decides. The P2 and P3 service tests prove the rules; these prove
 * nothing sits between the rules and a caller.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Portal accounts over HTTP")
class PortalAuthenticationTest {

    private static final String START_PASSWORD = "PortalStart12345";
    private static final String OWN_PASSWORD = "MyOwnSecret67890";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private StudentService studentService;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private ApplicationContext context;

    private PortalFixture fixture;
    private SchoolRef school;
    private StudentRef child;
    private GuardianRef mother;
    private String admin;

    @BeforeEach
    void setUp() {
        fixture = new PortalFixture(context);
        school = fixture.school("Http");
        child = fixture.enrolled(school, "Ayesha", school.sectionA());
        mother = fixture.guardianOf(school, child, "Mother");
        admin = tokenFor(fixture.adminId(school));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================
    // must_change_password (D4)
    // =====================================================================

    @Nested
    @DisplayName("a temporary password")
    class MustChangePassword {

        @Test
        @DisplayName("allows only me, change-password, refresh and logout")
        void onlyTheFourEndpointsAnswer() throws Exception {
            Session parent = newParent();
            assertThat(parent.user().get("mustChangePassword").asBoolean()).isTrue();

            assertThat(call(get("/api/v1/auth/me"), parent.access()).status()).isEqualTo(200);
            assertThat(call(refresh(parent.refresh()), null).status()).isEqualTo(200);

            List<String> blocked = List.of(
                    "/api/v1/notifications",
                    "/api/v1/notices/board",
                    "/api/v1/students",
                    "/api/v1/dashboard/admin",
                    "/api/v1/portal-accounts/students/" + child.uuid(),
                    "/api/v1/auth/me/",
                    "/api/v1/no-such-endpoint");
            for (String path : blocked) {
                Reply reply = call(get(path), parent.access());
                assertThat(reply.status()).as(path).isEqualTo(403);
                assertThat(reply.error()).as(path).isEqualTo("PASSWORD_CHANGE_REQUIRED");
            }
        }

        @Test
        @DisplayName("public endpoints stay public even when an old token is sent along")
        void publicStaysPublic() throws Exception {
            Session parent = newParent();

            assertThat(call(get("/api/v1/system/info"), parent.access()).status()).isEqualTo(200);
            assertThat(call(jsonPost("/api/v1/auth/login",
                    Map.of("email", parent.email(), "password", START_PASSWORD)), parent.access()).status())
                    .isEqualTo(200);
        }

        @Test
        @DisplayName("sign-out works while the flag is set")
        void logoutAllowed() throws Exception {
            Session parent = newParent();
            assertThat(call(jsonPost("/api/v1/auth/logout", Map.of("refreshToken", parent.refresh())),
                    parent.access()).status()).isEqualTo(204);
            assertThat(call(refresh(parent.refresh()), null).status()).isEqualTo(401);
        }

        @Test
        @DisplayName("changing the password lifts the restriction on the next request")
        void changingClearsTheFlag() throws Exception {
            Session parent = newParent();

            assertThat(changePassword(parent).status()).isEqualTo(204);

            // The same access token, re-read from the database on this request.
            assertThat(call(get("/api/v1/notifications"), parent.access()).status()).isEqualTo(200);
            assertThat(call(get("/api/v1/auth/me"), parent.access()).body()
                    .get("mustChangePassword").asBoolean()).isFalse();
            // Every other session ended with the old password.
            assertThat(call(refresh(parent.refresh()), null).status()).isEqualTo(401);
        }

        @Test
        @DisplayName("applies to staff too, and does not touch staff who already chose their own")
        void staffRegression() throws Exception {
            Long teacherId = fixture.teacher(school, "Sana");
            String teacherEmail = fixture.emailOf(school, teacherId);
            Session teacher = login(teacherEmail, PortalFixture.TEACHER_PASSWORD);

            Reply refused = call(get("/api/v1/students"), teacher.access());
            assertThat(refused.status()).isEqualTo(403);
            assertThat(refused.error()).isEqualTo("PASSWORD_CHANGE_REQUIRED");

            assertThat(call(jsonPost("/api/v1/auth/change-password", Map.of(
                    "currentPassword", PortalFixture.TEACHER_PASSWORD, "newPassword", OWN_PASSWORD)),
                    teacher.access()).status()).isEqualTo(204);
            Session changed = login(teacherEmail, OWN_PASSWORD);
            assertThat(call(get("/api/v1/students"), changed.access()).status()).isEqualTo(200);
            assertThat(call(get("/api/v1/notices/board"), changed.access()).status()).isEqualTo(200);

            // The administrator's account was never flagged.
            assertThat(call(get("/api/v1/students"), admin).status()).isEqualTo(200);
            assertThat(call(get("/api/v1/dashboard/admin"), admin).status()).isEqualTo(200);
        }

        @Test
        @DisplayName("an unauthenticated request is still a 401, not a password prompt")
        void unauthenticatedUnchanged() throws Exception {
            Reply reply = call(get("/api/v1/students"), null);
            assertThat(reply.status()).isEqualTo(401);
            assertThat(reply.error()).isEqualTo("TOKEN_INVALID");
        }
    }

    // =====================================================================
    // Revocation
    // =====================================================================

    @Nested
    @DisplayName("revocation")
    class Revocation {

        @Test
        @DisplayName("ends a portal login on its next request, its refresh and its next sign-in")
        void revokedParentIsOut() throws Exception {
            Session parent = ready(newParent());
            assertThat(call(get("/api/v1/notifications"), parent.access()).status()).isEqualTo(200);

            assertThat(call(post("/api/v1/portal-accounts/guardians/" + mother.uuid() + "/revoke"), admin)
                    .status()).isEqualTo(200);

            assertThat(call(get("/api/v1/auth/me"), parent.access()).status()).isEqualTo(401);
            assertThat(call(refresh(parent.refresh()), null).status()).isEqualTo(401);
            Reply relogin = call(jsonPost("/api/v1/auth/login",
                    Map.of("email", parent.email(), "password", OWN_PASSWORD)), null);
            assertThat(relogin.status()).isEqualTo(403);
            assertThat(relogin.error()).isEqualTo("ACCOUNT_SUSPENDED");
        }

        @Test
        @DisplayName("a teacher-parent keeps working as staff, without the parent role")
        void teacherParentKeepsTheirJob() throws Exception {
            Long teacherId = fixture.teacher(school, "Sana");
            String email = fixture.emailOf(school, teacherId);
            Session teacher = ready(new Session(email, PortalFixture.TEACHER_PASSWORD, null, null, null));

            assertThat(call(jsonPost("/api/v1/portal-accounts/guardians/" + mother.uuid(),
                    Map.of("email", email, "linkExistingAccount", true)), admin).status()).isEqualTo(201);
            Session both = login(email, OWN_PASSWORD);
            assertThat(roles(both.user())).containsExactlyInAnyOrder("TEACHER", "PARENT");

            call(post("/api/v1/portal-accounts/guardians/" + mother.uuid() + "/revoke"), admin);

            assertThat(call(get("/api/v1/students"), both.access()).status()).isEqualTo(200);
            assertThat(roles(call(get("/api/v1/auth/me"), both.access()).body())).containsExactly("TEACHER");
            assertThat(call(refresh(both.refresh()), null).status()).isEqualTo(401);
        }
    }

    // =====================================================================
    // Student accounts follow the student
    // =====================================================================

    @Nested
    @DisplayName("a student's login")
    class StudentStanding {

        @Test
        @DisplayName("stops working the moment the student leaves, and resumes if they return")
        void followsStudentStatus() throws Exception {
            Session pupil = ready(newStudent());
            assertThat(call(get("/api/v1/auth/me"), pupil.access()).status()).isEqualTo(200);

            setStatus(StudentStatus.GRADUATED);

            assertThat(call(get("/api/v1/auth/me"), pupil.access()).status()).isEqualTo(401);
            Reply relogin = call(jsonPost("/api/v1/auth/login",
                    Map.of("email", pupil.email(), "password", OWN_PASSWORD)), null);
            assertThat(relogin.status()).isEqualTo(403);
            assertThat(relogin.error()).isEqualTo("ACCOUNT_SUSPENDED");
            assertThat(call(refresh(pupil.refresh()), null).status()).isEqualTo(403);

            setStatus(StudentStatus.ACTIVE);
            assertThat(login(pupil.email(), OWN_PASSWORD).access()).isNotBlank();
        }

        @Test
        @DisplayName("stops working when the student is archived")
        void archived() throws Exception {
            Session pupil = ready(newStudent());

            fixture.run(school, () -> studentService.delete(child.uuid()));

            assertThat(call(get("/api/v1/auth/me"), pupil.access()).status()).isEqualTo(401);
            assertThat(call(jsonPost("/api/v1/auth/login",
                    Map.of("email", pupil.email(), "password", OWN_PASSWORD)), null).status()).isEqualTo(403);
        }

        @Test
        @DisplayName("a parent keeps signing in after their child graduates (D7)")
        void parentUnaffected() throws Exception {
            Session parent = ready(newParent());
            setStatus(StudentStatus.GRADUATED);

            assertThat(call(get("/api/v1/auth/me"), parent.access()).status()).isEqualTo(200);
            assertThat(login(parent.email(), OWN_PASSWORD).access()).isNotBlank();
        }
    }

    // =====================================================================
    // Who may administer portal accounts
    // =====================================================================

    @Nested
    @DisplayName("administration")
    class Administration {

        @Test
        @DisplayName("needs portal:manage, which only the school administrator holds")
        void onlyTheAdministrator() throws Exception {
            String path = "/api/v1/portal-accounts/students/" + child.uuid();
            Session parent = ready(newParent());
            Long teacherId = fixture.teacher(school, "Sana");
            Session teacher = ready(new Session(fixture.emailOf(school, teacherId),
                    PortalFixture.TEACHER_PASSWORD, null, null, null));

            assertThat(call(get(path), null).status()).isEqualTo(401);
            assertThat(call(get(path), teacher.access()).error()).isEqualTo("ACCESS_DENIED");
            assertThat(call(get(path), parent.access()).error()).isEqualTo("ACCESS_DENIED");
            assertThat(call(post("/api/v1/portal-accounts/guardians/" + mother.uuid() + "/revoke"),
                    parent.access()).status()).isEqualTo(403);
            assertThat(call(get(path), admin).status()).isEqualTo(200);
        }

        @Test
        @DisplayName("a request cannot choose the role or the school")
        void noEscalationThroughTheBody() throws Exception {
            SchoolRef other = fixture.school("Other");
            String guardian = "/api/v1/portal-accounts/guardians/" + mother.uuid();

            // Smuggled fields are refused outright: the API rejects unknown
            // properties, so they cannot even be silently ignored.
            for (Map.Entry<String, Object> smuggled : List.<Map.Entry<String, Object>>of(
                    Map.entry("roleCode", "SCHOOL_ADMIN"),
                    Map.entry("roles", List.of("SUPER_ADMIN")),
                    Map.entry("schoolId", other.id()))) {
                String email = email("escalate");
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("email", email);
                body.put("initialPassword", START_PASSWORD);
                body.put(smuggled.getKey(), smuggled.getValue());

                Reply reply = call(jsonPost(guardian, body), admin);
                assertThat(reply.status()).as(smuggled.getKey()).isEqualTo(400);
                List<User> created = transactionTemplate.execute(s -> userRepository.findAllByEmail(email));
                assertThat(created).as(smuggled.getKey()).isEmpty();
            }

            // The clean request gets exactly what the endpoint decides.
            String email = email("clean");
            assertThat(call(jsonPost(guardian, Map.of("email", email, "initialPassword", START_PASSWORD)),
                    admin).status()).isEqualTo(201);
            User created = transactionTemplate.execute(s ->
                    userRepository.findByEmailAndSchoolId(email, school.id()).orElseThrow());
            assertThat(created.roleCodes()).containsExactly("PARENT");
            assertThat(created.getSchoolId()).isEqualTo(school.id());
        }

        @Test
        @DisplayName("the staff API still refuses the portal roles at the door")
        void staffApiRefusesPortalRoles() throws Exception {
            for (String role : List.of("PARENT", "STUDENT")) {
                Reply reply = call(jsonPost("/api/v1/staff", Map.of(
                        "firstName", "Probe", "lastName", "Teacher", "gender", "FEMALE",
                        "phone", "+923001234567", "designation", "Teacher", "staffType", "TEACHING",
                        "joiningDate", "2024-04-01",
                        "login", Map.of("email", email("staff"), "initialPassword", START_PASSWORD,
                                "roleCode", role))), admin);
                assertThat(reply.status()).as(role).isEqualTo(400);
                assertThat(reply.error()).as(role).isEqualTo("VALIDATION_FAILED");
            }
        }

        @Test
        @DisplayName("malformed requests are refused before anything is created")
        void validation() throws Exception {
            String guardian = "/api/v1/portal-accounts/guardians/" + mother.uuid();
            assertThat(call(jsonPost(guardian, Map.of("email", email("a"), "linkExistingAccount", false)), admin)
                    .status()).as("new login without a password").isEqualTo(400);
            assertThat(call(jsonPost(guardian, Map.of("email", email("b"), "initialPassword", START_PASSWORD,
                    "linkExistingAccount", true)), admin).status()).as("shared login with a password").isEqualTo(400);
            assertThat(call(jsonPost("/api/v1/portal-accounts/students/" + child.uuid(),
                    Map.of("initialPassword", START_PASSWORD)), admin).status()).as("student without email").isEqualTo(400);
            assertThat(call(jsonPut("/api/v1/portal-accounts/links/" + child.uuid() + "/" + mother.uuid(),
                    Map.of()), admin).status()).as("access without a value").isEqualTo(400);
            // Nothing was created: the guardian still has no login (null fields are omitted).
            JsonNode guardianView = call(get("/api/v1/portal-accounts/students/" + child.uuid()), admin).body()
                    .get("guardians").get(0);
            assertThat(guardianView.has("account")).isFalse();
        }

        @Test
        @DisplayName("another school's students and guardians are not found")
        void crossTenant() throws Exception {
            SchoolRef other = fixture.school("Other");
            StudentRef theirChild = fixture.enrolled(other, "Theirs", other.sectionA());
            GuardianRef theirGuardian = fixture.guardianOf(other, theirChild, "Theirs");

            List<Reply> replies = List.of(
                    call(get("/api/v1/portal-accounts/students/" + theirChild.uuid()), admin),
                    call(jsonPost("/api/v1/portal-accounts/guardians/" + theirGuardian.uuid(),
                            Map.of("email", email("x"), "initialPassword", START_PASSWORD)), admin),
                    call(jsonPost("/api/v1/portal-accounts/students/" + theirChild.uuid(),
                            Map.of("email", email("y"), "initialPassword", START_PASSWORD)), admin),
                    call(jsonPut("/api/v1/portal-accounts/links/" + theirChild.uuid() + "/" + theirGuardian.uuid(),
                            Map.of("portalAccess", true)), admin),
                    call(post("/api/v1/portal-accounts/guardians/" + theirGuardian.uuid() + "/revoke"), admin));

            assertThat(replies).allSatisfy(reply -> {
                assertThat(reply.status()).isEqualTo(404);
                assertThat(reply.error()).isEqualTo("RESOURCE_NOT_FOUND");
            });
        }
    }

    // =====================================================================
    // Tokens
    // =====================================================================

    @Nested
    @DisplayName("tokens")
    class Tokens {

        @Test
        @DisplayName("carry no child: access is looked up on every request")
        void noChildInTheToken() throws Exception {
            StudentRef sibling = fixture.enrolled(school, "Bilal", school.sectionB());
            fixture.alsoGuardianOf(school, mother, sibling);
            Session parent = ready(newParent());
            call(jsonPut("/api/v1/portal-accounts/links/" + child.uuid() + "/" + mother.uuid(),
                    Map.of("portalAccess", true)), admin);
            call(jsonPut("/api/v1/portal-accounts/links/" + sibling.uuid() + "/" + mother.uuid(),
                    Map.of("portalAccess", true)), admin);

            Session signedIn = login(parent.email(), OWN_PASSWORD);
            var claims = jwtService.parseAndVerify(signedIn.access());

            assertThat(claims.keySet()).isSubsetOf(Set.of("sub", "uid", "sid", "roles", "iss", "iat", "exp", "jti"));
            assertThat(claims.get("roles", List.class)).containsExactly("PARENT");
            assertThat(signedIn.access()).doesNotContain(child.uuid().toString(), sibling.uuid().toString());
        }

        @Test
        @DisplayName("a token naming another school is refused")
        void wrongSchool() throws Exception {
            SchoolRef other = fixture.school("Other");
            User adminUser = transactionTemplate.execute(s ->
                    userRepository.findById(fixture.adminId(school)).orElseThrow());
            String forged = jwtService.issueAccessToken(adminUser.getId(), adminUser.getUuid(), other.id(),
                    adminUser.roleCodes());

            assertThat(call(get("/api/v1/auth/me"), forged).status()).isEqualTo(401);
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private record Session(String email, String password, String access, String refresh, JsonNode user) {
    }

    private record Reply(int status, JsonNode body) {
        String error() {
            return body == null || body.get("error") == null ? null : body.get("error").asString();
        }
    }

    /** A new parent login for the mother, created through the API and signed in. */
    private Session newParent() throws Exception {
        String email = email("mother");
        assertThat(call(jsonPost("/api/v1/portal-accounts/guardians/" + mother.uuid(),
                Map.of("email", email, "initialPassword", START_PASSWORD)), admin).status()).isEqualTo(201);
        return login(email, START_PASSWORD);
    }

    private Session newStudent() throws Exception {
        String email = email("pupil");
        assertThat(call(jsonPost("/api/v1/portal-accounts/students/" + child.uuid(),
                Map.of("email", email, "initialPassword", START_PASSWORD)), admin).status()).isEqualTo(201);
        return login(email, START_PASSWORD);
    }

    /** Replaces the temporary password and signs in afresh, as the account's owner would. */
    private Session ready(Session session) throws Exception {
        Session current = session.access() == null ? login(session.email(), session.password()) : session;
        assertThat(changePassword(current).status()).isEqualTo(204);
        return login(current.email(), OWN_PASSWORD);
    }

    private Reply changePassword(Session session) throws Exception {
        return call(jsonPost("/api/v1/auth/change-password",
                Map.of("currentPassword", session.password(), "newPassword", OWN_PASSWORD)), session.access());
    }

    private Session login(String email, String password) throws Exception {
        Reply reply = call(jsonPost("/api/v1/auth/login", Map.of("email", email, "password", password)), null);
        assertThat(reply.status()).as("login " + email).isEqualTo(200);
        return new Session(email, password, reply.body().get("accessToken").asString(),
                reply.body().get("refreshToken").asString(), reply.body().get("user"));
    }

    private MockHttpServletRequestBuilder refresh(String refreshToken) {
        return jsonPost("/api/v1/auth/refresh", Map.of("refreshToken", refreshToken));
    }

    private void setStatus(StudentStatus status) {
        fixture.run(school, () -> studentService.changeStatus(child.uuid(),
                new UpdateStudentStatusRequest(status, null)));
    }

    private String tokenFor(Long userId) {
        User user = transactionTemplate.execute(s -> userRepository.findById(userId).orElseThrow());
        return jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private MockHttpServletRequestBuilder jsonPost(String path, Object body) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private MockHttpServletRequestBuilder jsonPut(String path, Object body) {
        return put(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    /** Performs a request as a fresh client: no security context left over from the fixture. */
    private Reply call(MockHttpServletRequestBuilder request, String bearer) throws Exception {
        SecurityContextHolder.clearContext();
        if (bearer != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer);
        }
        MvcResult result = mvc.perform(request).andReturn();
        String content = result.getResponse().getContentAsString();
        return new Reply(result.getResponse().getStatus(), content.isBlank() ? null : json.readTree(content));
    }

    private static List<String> roles(JsonNode user) {
        List<String> roles = new ArrayList<>();
        user.get("roles").forEach(role -> roles.add(role.asString()));
        return roles;
    }

    private static String email(String local) {
        return local + "+" + UUID.randomUUID().toString().substring(0, 8) + "@http.test";
    }
}
