package com.schoolmanagement.people.hiring;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * The interview question bank, step Q1 (owner, 2026-12-16, V87): questions per post, one by one; repeated questions
 * refused; at most 300 a post; the edit conflict; the school wall; the switch; read-only mode; the round's paper copy
 * goes with the candidate.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff hiring: the interview question bank")
class HiringQuestionTest {

    private static final String QUESTIONS = "/api/v1/hiring/questions";

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private PortalFixture fixture;
    private SchoolRef schoolA;
    private SchoolRef schoolB;
    private Long principalA;
    private Long principalB;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        schoolA = fixture.school("Questions A");
        schoolB = fixture.school("Questions B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("added and listed per post; the post's first spelling kept; candidates' posts offered; marks checked")
    void addAndList() throws Exception {
        body(principalA, post("/api/v1/hiring/candidates").contentType(MediaType.APPLICATION_JSON).content(
                "{\"firstName\":\"Meena\",\"lastName\":\"Rao\",\"phone\":\"+919845000111\",\"appliedFor\":\"Clerk\","
                        + "\"staffType\":\"NON_TEACHING\",\"appliedOn\":\"2026-12-01\",\"consentHow\":\"IN_PERSON\"}"), 201);
        JsonNode first = add(principalA, "Mathematics teacher", "What is 7 x 8?", "2", "56");
        assertThat(first.get("post").asText()).isEqualTo("Mathematics teacher");
        assertThat(new BigDecimal(first.get("marks").asText())).isEqualByComparingTo("2");
        JsonNode second = add(principalA, "  mathematics   TEACHER ", "ಒಂದು ತ್ರಿಕೋನದ ಕೋನಗಳ ಮೊತ್ತ ಎಷ್ಟು?", "1.5", null);
        assertThat(second.get("post").asText()).as("the post's first spelling").isEqualTo("Mathematics teacher");
        assertThat(second.has("answerKey") && !second.get("answerKey").isNull()).isFalse();

        JsonNode list = body(principalA, get(QUESTIONS).param("post", "MATHEMATICS teacher"));
        assertThat(list).hasSize(2);
        assertThat(list.get(1).get("question").asText()).isEqualTo("ಒಂದು ತ್ರಿಕೋನದ ಕೋನಗಳ ಮೊತ್ತ ಎಷ್ಟು?");

        JsonNode posts = body(principalA, get(QUESTIONS + "/posts"));
        assertThat(posts.toString()).contains("\"post\":\"Clerk\",\"questions\":0")
                .contains("\"post\":\"Mathematics teacher\",\"questions\":2");

        assertThat(send(principalA, post(QUESTIONS).contentType(MediaType.APPLICATION_JSON)
                .content(question("Clerk", "Type a letter", "0", null))).getStatus()).isEqualTo(400);
        assertThat(send(principalA, post(QUESTIONS).contentType(MediaType.APPLICATION_JSON)
                .content(question("Clerk", "Type a letter", "101", null))).getStatus()).isEqualTo(400);
        assertThat(send(principalA, post(QUESTIONS).contentType(MediaType.APPLICATION_JSON)
                .content(question("Clerk", "   ", "5", null))).getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("a question and its answer key keep their line breaks; each line trimmed, spaces made one")
    void lineBreaksKept() throws Exception {
        JsonNode q = add(principalA, "Maths teacher", "  Answer these:\r\n1. Solve 2x + 5 = 15\n\n\n\n2.   Factor x² - 5x + 6  ",
                "10", "1. x = 5\n2. (x - 2)(x - 3)");
        assertThat(q.get("question").asText()).isEqualTo("Answer these:\n1. Solve 2x + 5 = 15\n\n2. Factor x² - 5x + 6");
        assertThat(q.get("answerKey").asText()).isEqualTo("1. x = 5\n2. (x - 2)(x - 3)");
        MockHttpServletResponse again = send(principalA, post(QUESTIONS).contentType(MediaType.APPLICATION_JSON)
                .content(question("Maths teacher", "answer these: 1. solve 2x + 5 = 15 2. factor x² - 5x + 6", "10", null)));
        assertThat(again.getStatus()).as("the same words on other lines are still the same question").isEqualTo(422);
    }

    @Test
    @DisplayName("the same question twice for a post is refused, ignoring capitals and extra spaces; another post may have it")
    void repeated() throws Exception {
        JsonNode one = add(principalA, "Clerk", "How do you file a letter?", "5", null);
        MockHttpServletResponse again = send(principalA, post(QUESTIONS).contentType(MediaType.APPLICATION_JSON)
                .content(question("clerk", "  how do YOU   file a letter? ", "3", null)));
        assertThat(again.getStatus()).isEqualTo(422);
        assertThat(again.getContentAsString()).contains("This question is already in the bank for Clerk.");
        add(principalA, "Librarian", "How do you file a letter?", "5", null);

        add(principalA, "Clerk", "What is a ledger?", "5", null);
        MockHttpServletResponse changedInto = send(principalA, put(QUESTIONS + "/" + one.get("id").asText())
                .contentType(MediaType.APPLICATION_JSON)
                .content(question("Clerk", "what is a LEDGER?", "5", one.get("version").asLong())));
        assertThat(changedInto.getStatus()).isEqualTo(422);
    }

    @Test
    @DisplayName("an edit conflict: the second person to change or remove the same question is told to reload")
    void editConflict() throws Exception {
        JsonNode q = add(principalA, "Clerk", "What is a ledger?", "5", null);
        String id = q.get("id").asText();
        long seen = q.get("version").asLong();
        JsonNode changed = body(principalA, put(QUESTIONS + "/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(question("Clerk", "What is a ledger book?", "4", seen)));
        assertThat(changed.get("question").asText()).isEqualTo("What is a ledger book?");

        MockHttpServletResponse late = send(principalA, put(QUESTIONS + "/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(question("Clerk", "What is a cash book?", "4", seen)));
        assertThat(late.getStatus()).isEqualTo(409);
        assertThat(late.getContentAsString()).contains("This record was changed by someone else. Reload and try again.");
        assertThat(send(principalA, delete(QUESTIONS + "/" + id).param("version", String.valueOf(seen))).getStatus())
                .isEqualTo(409);
        assertThat(send(principalA, delete(QUESTIONS + "/" + id)
                .param("version", changed.get("version").asText())).getStatus()).isEqualTo(204);
        assertThat(body(principalA, get(QUESTIONS).param("post", "Clerk"))).isEmpty();
    }

    @Test
    @DisplayName("at most 300 questions a post")
    void atMost300() throws Exception {
        fixture.run(schoolA, () -> jdbc.update("""
                INSERT INTO hiring_questions (uuid, school_id, post, question, marks, created_at, updated_at)
                SELECT gen_random_uuid(), ?, 'Clerk', 'Question ' || n, 1, NOW(), NOW() FROM generate_series(1, 300) n""",
                schoolA.id()));
        MockHttpServletResponse full = send(principalA, post(QUESTIONS).contentType(MediaType.APPLICATION_JSON)
                .content(question("Clerk", "One more", "1", null)));
        assertThat(full.getStatus()).isEqualTo(422);
        assertThat(full.getContentAsString()).contains("Clerk already has 300 questions");
        add(principalA, "Librarian", "One more", "1", null);
    }

    @Test
    @DisplayName("the school wall: school B can't read, change or remove school A's questions, even by SQL")
    void schoolWall() throws Exception {
        JsonNode q = add(principalA, "Clerk", "What is a ledger?", "5", "A book of accounts");
        String id = q.get("id").asText();

        assertThat(body(principalB, get(QUESTIONS).param("post", "Clerk"))).isEmpty();
        assertThat(body(principalB, get(QUESTIONS + "/posts"))).isEmpty();
        assertThat(send(principalB, put(QUESTIONS + "/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(question("Clerk", "Changed by B", "5", q.get("version").asLong()))).getStatus()).isEqualTo(404);
        assertThat(send(principalB, delete(QUESTIONS + "/" + id).param("version", q.get("version").asText())).getStatus())
                .isEqualTo(404);
        Long seenByB = TenantContext.runAs(schoolB.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM hiring_questions", Long.class)));
        assertThat(seenByB).isZero();
        assertThat(body(principalA, get(QUESTIONS).param("post", "Clerk")).get(0).get("question").asText())
                .isEqualTo("What is a ledger?");

        add(principalB, "Clerk", "What is a ledger?", "5", null);  // the same words in another school are its own
    }

    @Test
    @DisplayName("only with hiring:manage: an admin without the Hiring switch and a teacher are refused; read-only mode blocks changes")
    void accessAndReadOnly() throws Exception {
        Long adminA = ready(fixture.adminId(schoolA));
        Long teacherA = ready(fixture.teacher(schoolA, "Tara"));
        assertThat(send(adminA, get(QUESTIONS + "/posts")).getStatus()).isEqualTo(403);
        assertThat(send(teacherA, get(QUESTIONS).param("post", "Clerk")).getStatus()).isEqualTo(403);

        add(principalA, "Clerk", "What is a ledger?", "5", null);
        tx.executeWithoutResult(s -> jdbc.update(
                "UPDATE schools SET status = 'TRIAL', trial_ends_at = NOW() - INTERVAL '40 days', paid_until = NULL WHERE id = ?",
                schoolA.id()));
        assertThat(body(principalA, get(QUESTIONS).param("post", "Clerk"))).hasSize(1);
        MockHttpServletResponse refused = send(principalA, post(QUESTIONS).contentType(MediaType.APPLICATION_JSON)
                .content(question("Clerk", "Another", "5", null)));
        assertThat(refused.getStatus()).isBetween(400, 499);
        assertThat(refused.getContentAsString()).contains("read-only");
    }

    @Test
    @DisplayName("a round's paper copy goes with the round and its candidate")
    void paperCopyGoesWithCandidate() throws Exception {
        JsonNode c = body(principalA, post("/api/v1/hiring/candidates").contentType(MediaType.APPLICATION_JSON).content(
                "{\"firstName\":\"Meena\",\"lastName\":\"Rao\",\"phone\":\"+919845000111\",\"appliedFor\":\"Clerk\","
                        + "\"staffType\":\"NON_TEACHING\",\"appliedOn\":\"2026-12-01\",\"consentHow\":\"IN_PERSON\"}"), 201);
        String candidate = c.get("candidate").get("id").asText();
        body(principalA, post("/api/v1/hiring/candidates/" + candidate + "/rounds").contentType(MediaType.APPLICATION_JSON)
                .content("{\"roundName\":\"Written test\",\"interviewer\":\"Principal\",\"heldOn\":\"2026-12-02\",\"result\":\"PASSED\"}"), 201);
        fixture.run(schoolA, () -> jdbc.update(
                "UPDATE hiring_rounds SET paper_text = '1. What is a ledger? (5 marks)', paper_printed_at = NOW()"));
        assertThat(count()).isEqualTo(1);
        assertThat(send(principalA, delete("/api/v1/hiring/candidates/" + candidate)).getStatus()).isBetween(200, 204);
        assertThat(count()).isZero();
    }

    // =====================================================================

    private long count() {
        return TenantContext.runAs(schoolA.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM hiring_rounds WHERE paper_text IS NOT NULL", Long.class)));
    }

    private JsonNode add(Long user, String post, String question, String marks, String answerKey) throws Exception {
        return body(user, post(QUESTIONS).contentType(MediaType.APPLICATION_JSON).content(question(post, question, marks, answerKey)), 201);
    }

    private String question(String post, String question, String marks, String answerKey) throws Exception {
        return json.writeValueAsString(new java.util.LinkedHashMap<String, Object>() {{
            put("post", post);
            put("question", question);
            put("marks", new BigDecimal(marks));
            if (answerKey != null) {
                put("answerKey", answerKey);
            }
        }});
    }

    private String question(String post, String question, String marks, long version) throws Exception {
        return json.writeValueAsString(new java.util.LinkedHashMap<String, Object>() {{
            put("post", post);
            put("question", question);
            put("marks", new BigDecimal(marks));
            put("version", version);
        }});
    }

    private JsonNode body(Long user, MockHttpServletRequestBuilder request) throws Exception {
        return body(user, request, 200);
    }

    private JsonNode body(Long user, MockHttpServletRequestBuilder request, int status) throws Exception {
        MockHttpServletResponse reply = send(user, request);
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(status);
        return json.readTree(reply.getContentAsString());
    }

    private Long ready(Long userId) {
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", userId);
        return userId;
    }

    private MockHttpServletResponse send(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }
}
