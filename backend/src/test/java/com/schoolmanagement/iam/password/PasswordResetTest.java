package com.schoolmanagement.iam.password;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Getting back into an account, over HTTP with the full filter chain.
 *
 * <p>Each test is a way a reset feature commonly leaks: revealing which
 * addresses exist, links that work twice or forever, an old link undoing a
 * newer password, one school resetting another's accounts, or a reset quietly
 * reactivating a login the school had revoked.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(PasswordResetTest.CapturedMail.class)
@DisplayName("Password reset")
class PasswordResetTest {

    private static final String PARENT_START = "IrrelevantPass12345";
    private static final String NEW_PASSWORD = "BrandNewSecret4321";
    private static final String TEMPORARY = "OfficeTemp123456";

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private ApplicationContext context;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private CapturingMailer mailer;

    private PortalFixture fixture;
    private SchoolRef school;
    private StudentRef child;
    private GuardianRef mother;
    private Long parentId;
    private String parentEmail;
    private String admin;

    @BeforeEach
    void setUp() {
        mailer.sent.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Reset");
        child = fixture.enrolled(school, "Ayesha", school.sectionA());
        mother = fixture.guardianOf(school, child, "Mother");
        parentId = fixture.parentAccount(school, mother);
        parentEmail = fixture.emailOf(school, parentId);
        admin = tokenFor(fixture.adminId(school));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================
    // Self-service, by email
    // =====================================================================

    @Nested
    @DisplayName("asking for a link")
    class Asking {

        @Test
        @DisplayName("answers identically for a known and an unknown address")
        void noEnumeration() throws Exception {
            Reply known = call(jsonPost("/api/v1/auth/forgot-password", Map.of("email", parentEmail)), null);
            Reply unknown = call(jsonPost("/api/v1/auth/forgot-password",
                    Map.of("email", "nobody-" + UUID.randomUUID() + "@example.com")), null);

            assertThat(known.status()).isEqualTo(202);
            assertThat(unknown.status()).isEqualTo(202);
            assertThat(known.body()).isEqualTo(unknown.body());
            assertThat(mailFor(parentId)).isNotNull();
        }

        @Test
        @DisplayName("stores only a hash of the token, and the link names the school")
        void hashedAndNamed() throws Exception {
            requestLink(parentEmail);
            PasswordResetMailer.ResetMail mail = mailFor(parentId);
            String token = tokenOf(mail);

            assertThat(mail.link()).contains("/reset-password#token=");
            assertThat(mail.schoolName()).isNotBlank();
            List<String> stored = jdbc.queryForList(
                    "SELECT token_hash FROM password_reset_tokens WHERE user_id = ?", String.class, parentId);
            assertThat(stored).containsExactly(PasswordResetService.hash(token));
            assertThat(stored.getFirst()).isNotEqualTo(token);
        }

        @Test
        @DisplayName("is throttled: a second request inside the cooldown sends nothing")
        void throttled() throws Exception {
            requestLink(parentEmail);
            assertThat(mailFor(parentId)).isNotNull();
            requestLink(parentEmail);
            assertThat(mailer.sent.poll(700, TimeUnit.MILLISECONDS)).isNull();
        }

        @Test
        @DisplayName("sends nothing for a suspended account, yet answers the same")
        void suspendedGetsNothing() throws Exception {
            fixture.setUserStatus(school, parentId, "SUSPENDED");
            assertThat(requestLink(parentEmail).status()).isEqualTo(202);
            assertThat(mailer.sent.poll(700, TimeUnit.MILLISECONDS)).isNull();
        }

        @Test
        @DisplayName("gives each school's account its own link when an address is at two schools")
        void sharedAddress() throws Exception {
            SchoolRef other = fixture.school("ResetOther");
            String shared = "shared-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
            Long here = accountAt(school, shared);
            Long there = accountAt(other, shared);

            requestLink(shared);
            PasswordResetMailer.ResetMail first = mailer.sent.poll(5, TimeUnit.SECONDS);
            PasswordResetMailer.ResetMail second = mailer.sent.poll(5, TimeUnit.SECONDS);
            assertThat(List.of(first.userId(), second.userId())).containsExactlyInAnyOrder(here, there);

            // Using one link changes that account only.
            PasswordResetMailer.ResetMail forHere = first.userId().equals(here) ? first : second;
            assertThat(reset(tokenOf(forHere), NEW_PASSWORD).status()).isEqualTo(204);
            assertThat(passwordMatches(here, NEW_PASSWORD)).isTrue();
            assertThat(passwordMatches(there, NEW_PASSWORD)).isFalse();
        }
    }

    @Nested
    @DisplayName("using a link")
    class Using {

        @Test
        @DisplayName("sets the new password, signs out every session, and needs no further change")
        void resets() throws Exception {
            Session before = login(parentEmail, PARENT_START);
            String token = freshToken();

            assertThat(reset(token, NEW_PASSWORD).status()).isEqualTo(204);

            assertThat(loginStatus(parentEmail, PARENT_START)).isEqualTo(401);
            Session after = login(parentEmail, NEW_PASSWORD);
            assertThat(after.user().get("mustChangePassword").asBoolean()).isFalse();
            assertThat(call(jsonPost("/api/v1/auth/refresh", Map.of("refreshToken", before.refresh())), null).status())
                    .isEqualTo(401);
        }

        @Test
        @DisplayName("works once")
        void once() throws Exception {
            String token = freshToken();
            assertThat(reset(token, NEW_PASSWORD).status()).isEqualTo(204);

            Reply again = reset(token, "AnotherSecret98765");
            assertThat(again.status()).isEqualTo(400);
            assertThat(again.error()).isEqualTo("TOKEN_INVALID");
            assertThat(passwordMatches(parentId, NEW_PASSWORD)).isTrue();
        }

        @Test
        @DisplayName("stops working when it expires")
        void expires() throws Exception {
            String token = freshToken();
            jdbc.update("UPDATE password_reset_tokens SET expires_at = now() - interval '1 minute' WHERE user_id = ?",
                    parentId);

            assertThat(reset(token, NEW_PASSWORD).error()).isEqualTo("TOKEN_INVALID");
            assertThat(passwordMatches(parentId, PARENT_START)).isTrue();
        }

        @Test
        @DisplayName("is retired by a newer link")
        void supersededByNewerLink() throws Exception {
            String old = freshToken();
            jdbc.update("UPDATE password_reset_tokens SET created_at = now() - interval '5 minutes' WHERE user_id = ?",
                    parentId);
            String newer = freshToken();

            assertThat(reset(old, NEW_PASSWORD).error()).isEqualTo("TOKEN_INVALID");
            assertThat(reset(newer, NEW_PASSWORD).status()).isEqualTo(204);
        }

        @Test
        @DisplayName("cannot undo a password changed afterwards")
        void retiredByPasswordChange() throws Exception {
            String token = freshToken();
            Session session = login(parentEmail, PARENT_START);
            assertThat(call(jsonPost("/api/v1/auth/change-password",
                    Map.of("currentPassword", PARENT_START, "newPassword", "ChangedMyself2468")), session.access())
                    .status()).isEqualTo(204);

            assertThat(reset(token, NEW_PASSWORD).error()).isEqualTo("TOKEN_INVALID");
            assertThat(passwordMatches(parentId, "ChangedMyself2468")).isTrue();
        }

        @Test
        @DisplayName("fails for an account suspended after the link was sent")
        void suspendedAfterwards() throws Exception {
            String token = freshToken();
            fixture.setUserStatus(school, parentId, "SUSPENDED");
            assertThat(reset(token, NEW_PASSWORD).error()).isEqualTo("TOKEN_INVALID");
        }

        @Test
        @DisplayName("rejects a made-up token and a short password")
        void rejectsBadInput() throws Exception {
            assertThat(reset("not-a-real-token", NEW_PASSWORD).error()).isEqualTo("TOKEN_INVALID");
            assertThat(reset(freshToken(), "short").status()).isEqualTo(400);
        }

        @Test
        @DisplayName("lifts a lockout")
        void unlocks() throws Exception {
            for (int i = 0; i < 5; i++) {
                loginStatus(parentEmail, "WrongPassword000");
            }
            // Locked: refused even with the right password, as a wrong one is.
            assertThat(loginStatus(parentEmail, PARENT_START)).isEqualTo(401);

            assertThat(reset(freshToken(), NEW_PASSWORD).status()).isEqualTo(204);
            assertThat(loginStatus(parentEmail, NEW_PASSWORD)).isEqualTo(200);
        }
    }

    // =====================================================================
    // The school office
    // =====================================================================

    @Nested
    @DisplayName("an administrator's reset")
    class ByAdministrator {

        @Test
        @DisplayName("gives a teacher a temporary password that must be changed, and signs them out")
        void staff() throws Exception {
            Long teacherId = fixture.teacher(school, "Nadia");
            String teacherEmail = fixture.emailOf(school, teacherId);
            Session before = login(teacherEmail, PortalFixture.TEACHER_PASSWORD);

            Reply reply = call(jsonPost("/api/v1/staff/" + staffIdOf(teacherEmail) + "/reset-password",
                    Map.of("temporaryPassword", TEMPORARY)), admin);
            assertThat(reply.status()).isEqualTo(204);

            assertThat(loginStatus(teacherEmail, PortalFixture.TEACHER_PASSWORD)).isEqualTo(401);
            assertThat(login(teacherEmail, TEMPORARY).user().get("mustChangePassword").asBoolean()).isTrue();
            assertThat(call(jsonPost("/api/v1/auth/refresh", Map.of("refreshToken", before.refresh())), null).status())
                    .isEqualTo(401);
        }

        @Test
        @DisplayName("is refused to a teacher, who lacks user:manage")
        void teacherCannot() throws Exception {
            Long teacherId = fixture.teacher(school, "Nadia");
            Long otherId = fixture.teacher(school, "Imran");
            // A new staff login starts on a temporary password; clear that so
            // the refusal below is the permission check, not D4's.
            jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", teacherId);
            String teacher = tokenFor(teacherId);

            Reply reply = call(jsonPost("/api/v1/staff/" + staffIdOf(fixture.emailOf(school, otherId))
                    + "/reset-password", Map.of("temporaryPassword", TEMPORARY)), teacher);
            assertThat(reply.status()).isEqualTo(403);
            assertThat(reply.error()).isEqualTo("ACCESS_DENIED");
        }

        @Test
        @DisplayName("cannot reach another school's staff or families")
        void otherSchool() throws Exception {
            SchoolRef other = fixture.school("ResetForeign");
            Long theirTeacher = fixture.teacher(other, "Zara");
            String theirStaffId = TenantContext.runAs(other.id(), () -> transactionTemplate.execute(s -> jdbc.queryForObject(
                    "SELECT s.uuid::text FROM staff s JOIN users u ON u.id = s.user_id WHERE u.id = ?",
                    String.class, theirTeacher)));
            StudentRef theirChild = fixture.enrolled(other, "Omar", other.sectionA());
            GuardianRef theirParent = fixture.guardianOf(other, theirChild, "Father");
            fixture.parentAccount(other, theirParent);

            assertThat(call(jsonPost("/api/v1/staff/" + theirStaffId + "/reset-password",
                    Map.of("temporaryPassword", TEMPORARY)), admin).status()).isEqualTo(404);
            assertThat(call(jsonPost("/api/v1/portal-accounts/guardians/" + theirParent.uuid() + "/reset-password",
                    Map.of("temporaryPassword", TEMPORARY)), admin).status()).isEqualTo(404);
            assertThat(passwordMatches(theirTeacher, PortalFixture.TEACHER_PASSWORD)).isTrue();
        }

        @Test
        @DisplayName("resets a parent's login without reinstating a revoked one")
        void parentStaysRevoked() throws Exception {
            String path = "/api/v1/portal-accounts/guardians/" + mother.uuid();
            assertThat(call(jsonPost(path + "/reset-password", Map.of("temporaryPassword", TEMPORARY)), admin).status())
                    .isEqualTo(204);
            assertThat(login(parentEmail, TEMPORARY).user().get("mustChangePassword").asBoolean()).isTrue();

            assertThat(call(post(path + "/revoke"), admin).status()).isEqualTo(200);
            assertThat(call(jsonPost(path + "/reset-password", Map.of("temporaryPassword", "SecondTemp98765")), admin)
                    .status()).isEqualTo(204);
            assertThat(loginStatus(parentEmail, "SecondTemp98765")).isEqualTo(403);
        }

        @Test
        @DisplayName("resets a student's login")
        void student() throws Exception {
            Long studentUser = fixture.studentAccount(school, child);
            assertThat(call(jsonPost("/api/v1/portal-accounts/students/" + child.uuid() + "/reset-password",
                    Map.of("temporaryPassword", TEMPORARY)), admin).status()).isEqualTo(204);
            assertThat(passwordMatches(studentUser, TEMPORARY)).isTrue();
        }

        @Test
        @DisplayName("is not for your own account")
        void notYourOwn() throws Exception {
            fixture.linkGuardianToAccount(school, mother, fixture.adminId(school));
            Reply reply = call(jsonPost("/api/v1/portal-accounts/guardians/" + mother.uuid() + "/reset-password",
                    Map.of("temporaryPassword", TEMPORARY)), admin);
            assertThat(reply.status()).isEqualTo(422);
        }

        @Test
        @DisplayName("rejects a temporary password that is too short")
        void tooShort() throws Exception {
            assertThat(call(jsonPost("/api/v1/portal-accounts/guardians/" + mother.uuid() + "/reset-password",
                    Map.of("temporaryPassword", "short")), admin).status()).isEqualTo(400);
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private String freshToken() throws Exception {
        mailer.sent.clear();
        requestLink(parentEmail);
        return tokenOf(mailFor(parentId));
    }

    private Reply requestLink(String email) throws Exception {
        return call(jsonPost("/api/v1/auth/forgot-password", Map.of("email", email)), null);
    }

    private Reply reset(String token, String password) throws Exception {
        return call(jsonPost("/api/v1/auth/reset-password", Map.of("token", token, "newPassword", password)), null);
    }

    private PasswordResetMailer.ResetMail mailFor(Long userId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        List<PasswordResetMailer.ResetMail> others = new ArrayList<>();
        try {
            while (System.currentTimeMillis() < deadline) {
                PasswordResetMailer.ResetMail mail = mailer.sent.poll(200, TimeUnit.MILLISECONDS);
                if (mail != null && mail.userId().equals(userId)) {
                    return mail;
                }
                if (mail != null) {
                    others.add(mail);
                }
            }
            return null;
        } finally {
            mailer.sent.addAll(others);
        }
    }

    private static String tokenOf(PasswordResetMailer.ResetMail mail) {
        assertThat(mail).as("a reset email was sent").isNotNull();
        return mail.link().substring(mail.link().indexOf("#token=") + "#token=".length());
    }

    private boolean passwordMatches(Long userId, String password) {
        User user = transactionTemplate.execute(s -> userRepository.findById(userId).orElseThrow());
        return passwordEncoder.matches(password, user.getPasswordHash());
    }

    private Long accountAt(SchoolRef at, String email) {
        return TenantContext.runAs(at.id(), () -> transactionTemplate.execute(status -> {
            User user = new User(at.id(), email, passwordEncoder.encode(PARENT_START), "Shared", "Person");
            user.addRole(roleRepository.findSystemRoleByCode("PARENT").orElseThrow());
            return userRepository.save(user).getId();
        }));
    }

    private String staffIdOf(String email) throws Exception {
        JsonNode page = call(get("/api/v1/staff").param("size", "100"), admin).body();
        for (JsonNode member : page.get("content")) {
            if (member.get("email") != null && email.equalsIgnoreCase(member.get("email").asString())) {
                return member.get("id").asString();
            }
        }
        return TenantContext.runAs(school.id(), () -> transactionTemplate.execute(s -> jdbc.queryForObject(
                "SELECT s.uuid::text FROM staff s JOIN users u ON u.id = s.user_id WHERE LOWER(u.email) = LOWER(?)",
                String.class, email)));
    }

    private Session login(String email, String password) throws Exception {
        Reply reply = call(jsonPost("/api/v1/auth/login", Map.of("email", email, "password", password)), null);
        assertThat(reply.status()).as("login for " + email).isEqualTo(200);
        return new Session(reply.body().get("accessToken").asString(), reply.body().get("refreshToken").asString(),
                reply.body().get("user"));
    }

    private int loginStatus(String email, String password) throws Exception {
        return call(jsonPost("/api/v1/auth/login", Map.of("email", email, "password", password)), null).status();
    }

    private String tokenFor(Long userId) {
        User user = transactionTemplate.execute(s -> userRepository.findById(userId).orElseThrow());
        return jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private MockHttpServletRequestBuilder jsonPost(String path, Object body) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private Reply call(MockHttpServletRequestBuilder request, String bearer) throws Exception {
        SecurityContextHolder.clearContext();
        if (bearer != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer);
        }
        MvcResult result = mvc.perform(request).andReturn();
        String content = result.getResponse().getContentAsString();
        return new Reply(result.getResponse().getStatus(), content.isBlank() ? null : json.readTree(content));
    }

    private record Session(String access, String refresh, JsonNode user) {
    }

    private record Reply(int status, JsonNode body) {
        String error() {
            return body == null || body.get("error") == null ? null : body.get("error").asString();
        }
    }

    /** Collects emails instead of sending them. */
    static class CapturingMailer implements PasswordResetMailer {
        final BlockingQueue<ResetMail> sent = new LinkedBlockingQueue<>();

        @Override
        public void send(ResetMail mail) {
            sent.add(mail);
        }
    }

    @TestConfiguration
    static class CapturedMail {
        @Bean
        @Primary
        CapturingMailer capturingMailer() {
            return new CapturingMailer();
        }
    }
}
