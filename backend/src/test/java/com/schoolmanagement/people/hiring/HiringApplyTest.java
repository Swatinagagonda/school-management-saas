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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * The apply link, step A2 (owner, 2026-12-16): the school's settings; the public page and form with no sign-in; the
 * agreement recorded from the link; the same application once; the spam trap; a new link stops the old; closed or
 * read-only means not open; the school wall; the switch; the rate limit.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff hiring: the apply link")
class HiringApplyTest {

    private static final String LINK = "/api/v1/hiring/apply-link";
    private static final String PUBLIC = "/api/v1/public/apply/";
    private static final AtomicInteger ADDRESS = new AtomicInteger(1);
    private static final byte[] PDF = "%PDF-1.4\n%%EOF".getBytes(StandardCharsets.US_ASCII);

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
        schoolA = fixture.school("Apply A");
        schoolB = fixture.school("Apply B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("settings: off until saved; open needs a post; posts once each; a random code; the edit conflict")
    void settings() throws Exception {
        JsonNode none = body(principalA, get(LINK));
        assertThat(none.get("enabled").asBoolean()).isFalse();
        assertThat(none.has("link")).isFalse();
        assertThat(send(principalA, put(LINK).contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":true,\"openPosts\":[\" \"]}")).getStatus()).isEqualTo(422);

        JsonNode open = open(principalA, "Maths teacher", "Clerk", "  clerk ");
        assertThat(open.get("openPosts").toString()).isEqualTo("[\"Maths teacher\",\"Clerk\"]");
        String code = code(open);
        assertThat(code).matches("[A-Za-z0-9_-]{43}").doesNotContain(String.valueOf(schoolA.id()));

        MockHttpServletResponse late = send(principalA, put(LINK).contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":false,\"openPosts\":[\"Clerk\"],\"version\":" + (open.get("version").asLong() - 1) + "}"));
        assertThat(late.getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("the public page, with no sign-in: the school, its open posts and its notice; an unknown code is not open")
    void publicPage() throws Exception {
        String code = code(open(principalA, "Maths teacher"));
        JsonNode page = json.readTree(anonymous(get(PUBLIC + code)).getContentAsString());
        assertThat(page.get("schoolName").asText()).isEqualTo(schoolName(schoolA));
        assertThat(page.get("openPosts").toString()).isEqualTo("[\"Maths teacher\"]");
        assertThat(page.get("notice").get("points").toString()).contains("Data Protection Board of India");
        assertThat(page.toString()).doesNotContain("candidates", "phone\":\"+");

        assertThat(anonymous(get(PUBLIC + "x".repeat(43))).getStatus()).isEqualTo(404);
        assertThat(anonymous(get(PUBLIC + "short")).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("an application becomes an Applied candidate from the link, with the agreement and resume; checked first")
    void apply() throws Exception {
        String code = code(open(principalA, "Maths teacher", "Clerk"));
        MockHttpServletResponse sent = anonymous(form(code, Map.of("post", "maths TEACHER", "keepOnFile", "true"))
                .file(new MockMultipartFile("resume", "Asha CV.pdf", "application/pdf", PDF)));
        assertThat(sent.getStatus()).as(sent.getContentAsString()).isEqualTo(200);
        assertThat(sent.getContentAsString()).contains("Thank you");

        JsonNode list = body(principalA, get("/api/v1/hiring/candidates"));
        assertThat(list.get("totalElements").asInt()).isEqualTo(1);
        String id = list.get("content").get(0).get("id").asText();
        JsonNode c = body(principalA, get("/api/v1/hiring/candidates/" + id)).get("candidate");
        assertThat(c.get("stage").asText()).isEqualTo("APPLIED");
        assertThat(c.get("source").asText()).isEqualTo("APPLY_LINK");
        assertThat(c.get("consentHow").asText()).isEqualTo("APPLY_LINK");
        assertThat(c.get("consentNotice").asText()).isEqualTo(HiringNotice.VERSION);
        assertThat(c.get("appliedFor").asText()).as("the post as the school wrote it").isEqualTo("Maths teacher");
        assertThat(c.get("keepOnFile").asBoolean()).isTrue();
        assertThat(c.get("resume").get("fileName").asText()).isEqualTo("Asha CV.pdf");

        assertThat(anonymous(form(code, Map.of("agreed", "false"))).getStatus()).as("no agreement").isEqualTo(422);
        assertThat(anonymous(form(code, Map.of("post", "Driver"))).getStatus()).as("not an open post").isEqualTo(422);
        assertThat(anonymous(form(code, Map.of("phone", "call me"))).getStatus()).isEqualTo(422);
        assertThat(anonymous(form(code, Map.of("email", "not-an-email"))).getStatus()).isEqualTo(422);
        assertThat(anonymous(form(code, Map.of("post", "Clerk"))
                .file(new MockMultipartFile("resume", "cv.pdf", "application/pdf", "text".getBytes(StandardCharsets.UTF_8))))
                .getStatus()).as("a resume that is not a PDF or .docx").isEqualTo(422);
        assertThat(body(principalA, get("/api/v1/hiring/candidates")).get("totalElements").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("the same phone for the same post within 30 days is one application; another post is another; the spam trap adds nothing")
    void sameApplicationAndSpam() throws Exception {
        String code = code(open(principalA, "Maths teacher", "Clerk"));
        assertThat(anonymous(form(code, Map.of())).getStatus()).isEqualTo(200);
        MockHttpServletResponse again = anonymous(form(code, Map.of("phone", "+91 98450 00111", "post", "Maths Teacher")));
        assertThat(again.getStatus()).isEqualTo(200);
        assertThat(again.getContentAsString()).as("the same thank-you").contains("Thank you");
        assertThat(count()).isEqualTo(1);
        assertThat(anonymous(form(code, Map.of("post", "Clerk"))).getStatus()).isEqualTo(200);
        assertThat(count()).isEqualTo(2);

        assertThat(anonymous(form(code, Map.of("phone", "+919845000999", "website", "http://spam.example"))).getStatus()).isEqualTo(200);
        assertThat(count()).as("the spam trap adds nothing").isEqualTo(2);
    }

    @Test
    @DisplayName("a new link stops the old one at once; a closed link or a read-only school is not open")
    void renewCloseReadOnly() throws Exception {
        JsonNode open = open(principalA, "Clerk");
        String old = code(open);
        JsonNode renewed = body(principalA, post(LINK + "/renew").param("version", open.get("version").asText()));
        String fresh = code(renewed);
        assertThat(fresh).isNotEqualTo(old);
        assertThat(anonymous(get(PUBLIC + old)).getStatus()).isEqualTo(404);
        assertThat(anonymous(form(old, Map.of("post", "Clerk"))).getStatus()).isEqualTo(404);
        assertThat(anonymous(get(PUBLIC + fresh)).getStatus()).isEqualTo(200);

        body(principalA, put(LINK).contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":false,\"openPosts\":[\"Clerk\"],\"version\":" + renewed.get("version").asLong() + "}"));
        assertThat(anonymous(get(PUBLIC + fresh)).getStatus()).as("closed").isEqualTo(404);

        JsonNode reopened = open(principalA, "Clerk");
        tx.executeWithoutResult(s -> jdbc.update(
                "UPDATE schools SET status = 'TRIAL', trial_ends_at = NOW() - INTERVAL '40 days', paid_until = NULL WHERE id = ?",
                schoolA.id()));
        assertThat(anonymous(get(PUBLIC + code(reopened))).getStatus()).as("read-only").isEqualTo(404);
        assertThat(anonymous(form(code(reopened), Map.of("post", "Clerk"))).getStatus()).isEqualTo(404);
        assertThat(count()).isZero();
    }

    @Test
    @DisplayName("the school wall: a link adds only to its own school; each school's settings are its own; only hiring:manage")
    void wallAndSwitch() throws Exception {
        String codeA = code(open(principalA, "Clerk"));
        assertThat(body(principalB, get(LINK)).has("link")).as("B has its own settings").isFalse();
        String codeB = code(open(principalB, "Driver"));
        assertThat(codeB).isNotEqualTo(codeA);
        assertThat(anonymous(form(codeA, Map.of("post", "Clerk"))).getStatus()).isEqualTo(200);
        assertThat(body(principalB, get("/api/v1/hiring/candidates")).get("totalElements").asInt()).isZero();
        assertThat(anonymous(form(codeB, Map.of("post", "Clerk"))).getStatus()).as("A's post is not open at B").isEqualTo(422);

        Long adminA = ready(fixture.adminId(schoolA));
        assertThat(send(adminA, get(LINK)).getStatus()).isEqualTo(403);
        assertThat(anonymous(get(LINK)).getStatus()).isIn(401, 403);
    }

    @Test
    @DisplayName("A3: candidates from the link are marked, counted and found with the filter; the office's are not")
    void fromApplyLinkFilter() throws Exception {
        String code = code(open(principalA, "Clerk"));
        assertThat(anonymous(form(code, Map.of("post", "Clerk"))).getStatus()).isEqualTo(200);
        assertThat(send(principalA, post("/api/v1/hiring/candidates").contentType(MediaType.APPLICATION_JSON).content(
                "{\"firstName\":\"Office\",\"lastName\":\"Added\",\"phone\":\"+919845000222\",\"appliedFor\":\"Clerk\","
                        + "\"staffType\":\"NON_TEACHING\",\"appliedOn\":\"2026-12-01\",\"consentHow\":\"IN_PERSON\"}")).getStatus()).isEqualTo(201);

        assertThat(body(principalA, get("/api/v1/hiring/candidates")).get("totalElements").asInt()).isEqualTo(2);
        JsonNode fromLink = body(principalA, get("/api/v1/hiring/candidates").param("source", "APPLY_LINK"));
        assertThat(fromLink.get("totalElements").asInt()).isEqualTo(1);
        assertThat(fromLink.get("content").get(0).get("firstName").asText()).isEqualTo("Asha");
        assertThat(fromLink.get("content").get(0).get("source").asText()).isEqualTo("APPLY_LINK");
        JsonNode office = body(principalA, get("/api/v1/hiring/candidates").param("source", "OFFICE"));
        assertThat(office.get("content").get(0).get("firstName").asText()).isEqualTo("Office");
        assertThat(body(principalA, get("/api/v1/hiring/candidates/counts")).get("fromApplyLink").asInt()).isEqualTo(1);
        assertThat(body(principalB, get("/api/v1/hiring/candidates/counts")).get("fromApplyLink").asInt()).as("the school wall").isZero();
    }

    @Test
    @DisplayName("the rate limit: one address sending again and again is told to slow down")
    void rateLimit() throws Exception {
        String code = code(open(principalA, "Clerk"));
        int refused = 0;
        for (int i = 0; i < PublicApplyController.APPLY_PER_MINUTE + 2; i++) {
            MockMultipartHttpServletRequestBuilder same = form(code, Map.of("post", "Clerk", "phone", "+9198450001" + (10 + i)));
            same.with(r -> {
                r.setRemoteAddr("10.99.99.99");
                return r;
            });
            if (mvc.perform(same).andReturn().getResponse().getStatus() == 429) {
                refused++;
            }
        }
        assertThat(refused).isEqualTo(2);
    }

    // =====================================================================

    private JsonNode open(Long principal, String... posts) throws Exception {
        JsonNode now = body(principal, get(LINK));
        String version = now.get("version").asLong() < 0 ? "" : ",\"version\":" + now.get("version").asLong();
        return body(principal, put(LINK).contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":true,\"openPosts\":" + json.writeValueAsString(posts) + version + "}"));
    }

    private static String code(JsonNode settings) {
        String link = settings.get("link").asText();
        return link.substring(link.lastIndexOf('/') + 1);
    }

    private MockMultipartHttpServletRequestBuilder form(String code, Map<String, String> changes) {
        Map<String, String> fields = new java.util.LinkedHashMap<>(Map.of(
                "firstName", "Asha", "lastName", "Rao", "phone", "+919845000111", "email", "asha@example.com",
                "post", "Maths teacher", "staffType", "TEACHING", "qualification", "M.Sc., B.Ed.", "experienceYears", "3",
                "agreed", "true"));
        fields.putAll(changes);
        MockMultipartHttpServletRequestBuilder request = multipart(PUBLIC + code);
        fields.forEach(request::param);
        return request;
    }

    private MockHttpServletResponse anonymous(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        String address = "10.0." + (ADDRESS.get() / 250) + "." + (ADDRESS.getAndIncrement() % 250 + 1);
        request.with(r -> {
            r.setRemoteAddr(address);
            return r;
        });
        return mvc.perform(request).andReturn().getResponse();
    }

    private long count() {
        return TenantContext.runAs(schoolA.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM hiring_candidates", Long.class)));
    }

    private String schoolName(SchoolRef school) {
        return tx.execute(s -> jdbc.queryForObject("SELECT name FROM schools WHERE id = ?", String.class, school.id()));
    }

    private JsonNode body(Long user, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        MockHttpServletResponse reply = send(user, request);
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(200);
        return json.readTree(reply.getContentAsString());
    }

    private Long ready(Long userId) {
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", userId);
        return userId;
    }

    private MockHttpServletResponse send(Long userId, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }
}
