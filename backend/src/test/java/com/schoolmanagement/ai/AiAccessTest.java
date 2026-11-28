package com.schoolmanagement.ai;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Every AI endpoint is refused on the server for the wrong role (owner, 2026-11-28), not only hidden in the menu:
 * a teacher on the principal and student endpoints, a student on the teacher and settings endpoints, and a parent
 * on all of them. Each request is otherwise valid, so the refusal is the permission check and nothing else.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("AI endpoints, by role")
class AiAccessTest {

    private static final String DRAFT = "{\"kind\":\"QUESTIONS\",\"classId\":\"%s\",\"subjectId\":\"%s\",\"topic\":\"Fractions\"}"
            .formatted(UUID.randomUUID(), UUID.randomUUID());
    private static final String SETTINGS = "{\"enabled\":true,\"mode\":\"SIMULATED\",\"studentHelperOn\":true,\"monthlyLimit\":300}";

    private static final Endpoint TEACHER_DRAFT = new Endpoint("teacher draft", () -> post("/api/v1/ai/teacher/draft"), DRAFT);
    private static final Endpoint SUMMARY = new Endpoint("principal summary", () -> post("/api/v1/ai/principal/summary"), null);
    private static final Endpoint QUESTIONS = new Endpoint("principal questions", () -> get("/api/v1/ai/principal/questions"), null);
    private static final Endpoint ASK = new Endpoint("principal ask", () -> post("/api/v1/ai/principal/ask"), "{\"question\":\"STRENGTH\"}");
    private static final Endpoint STUDENT_HELP = new Endpoint("student help", () -> post("/api/v1/ai/student/help"),
            "{\"kind\":\"EXPLAIN\",\"question\":\"What is a fraction?\"}");
    private static final Endpoint SETTINGS_READ = new Endpoint("settings read", () -> get("/api/v1/settings/ai"), null);
    private static final Endpoint SETTINGS_SAVE = new Endpoint("settings save", () -> put("/api/v1/settings/ai"), SETTINGS);

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private TransactionTemplate tx;
    @Autowired private JdbcTemplate jdbc;

    private SchoolRef school;
    private Long teacher;
    private Long student;
    private Long parent;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        PortalFixture fixture = new PortalFixture(context);
        school = fixture.school("AI access");
        teacher = fixture.teacher(school, "Sana");
        StudentRef asha = fixture.enrolled(school, "Asha", school.sectionA());
        student = fixture.studentAccount(school, asha);
        GuardianRef mother = fixture.guardianOf(school, asha, "Mother");
        parent = fixture.parentAccount(school, mother);
        fixture.grantPortalAccess(school, mother.linkId());
        // New logins must change their password first, and that gate also answers 403. Clear it, so a 403 here
        // can only be the permission check.
        for (Long id : List.of(teacher, student, parent)) {
            jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", id);
        }
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("a teacher is refused on the principal and student endpoints")
    void teacher() throws Exception {
        forbidden(teacher, List.of(SUMMARY, QUESTIONS, ASK, STUDENT_HELP));
    }

    @Test
    @DisplayName("a student is refused on the teacher and settings endpoints")
    void student() throws Exception {
        forbidden(student, List.of(TEACHER_DRAFT, SETTINGS_READ, SETTINGS_SAVE));
    }

    @Test
    @DisplayName("a parent is refused on every AI endpoint")
    void parent() throws Exception {
        forbidden(parent, List.of(TEACHER_DRAFT, SUMMARY, QUESTIONS, ASK, STUDENT_HELP, SETTINGS_READ, SETTINGS_SAVE));
    }

    @Test
    @DisplayName("the right role gets past the permission check (here: AI is off, so a plain refusal, not forbidden)")
    void rightRolePasses() throws Exception {
        int teacherDraft = call(teacher, TEACHER_DRAFT);
        int studentHelp = call(student, STUDENT_HELP);
        assertThat(teacherDraft).as("teacher draft").isNotIn(401, 403);
        assertThat(studentHelp).as("student help").isNotIn(401, 403);
    }

    // =====================================================================

    private void forbidden(Long userId, List<Endpoint> endpoints) throws Exception {
        for (Endpoint endpoint : endpoints) {
            var response = mvc.perform(request(userId, endpoint)).andReturn().getResponse();
            assertThat(response.getStatus()).as(endpoint.name()).isEqualTo(403);
            assertThat(response.getContentAsString()).as(endpoint.name()).doesNotContain("PASSWORD_CHANGE_REQUIRED");
        }
    }

    private int call(Long userId, Endpoint endpoint) throws Exception {
        return mvc.perform(request(userId, endpoint)).andReturn().getResponse().getStatus();
    }

    private MockHttpServletRequestBuilder request(Long userId, Endpoint endpoint) {
        MockHttpServletRequestBuilder request = endpoint.request().get().header("Authorization", token(userId));
        if (endpoint.body() != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(endpoint.body());
        }
        return request;
    }

    private String token(Long userId) {
        User user = TenantContext.runAs(school.id(), () -> tx.execute(s -> userRepository.findById(userId).orElseThrow()));
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private record Endpoint(String name, Supplier<MockHttpServletRequestBuilder> request, String body) {
    }
}
