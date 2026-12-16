package com.schoolmanagement.people.hiring;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.iam.access.AdminAccessService;
import com.schoolmanagement.iam.access.AdminFeature;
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

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Staff hiring, step H1 (owner, 2026-12-15, V82): candidates, stages, interview rounds, the edit conflict, delete,
 * the 12-month removal, the school wall, the campus limit, the switches and read-only mode. Never an Aadhaar number.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff hiring: candidates and interview rounds")
class HiringTest {

    private static final String HIRING = "/api/v1/hiring";

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;
    @Autowired private HiringRetentionJob retention;

    private PortalFixture fixture;
    private SchoolRef schoolA;
    private SchoolRef schoolB;
    private Long principalA;
    private Long principalB;
    private Long adminA;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        schoolA = fixture.school("Hiring A");
        schoolB = fixture.school("Hiring B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        adminA = ready(fixture.adminId(schoolA));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("added, listed, searched and counted; Kannada and Hindi names kept as typed; no Aadhaar anywhere")
    void addListSearch() throws Exception {
        JsonNode meena = add(principalA, "Meena", "Rao", "Mathematics teacher");
        add(principalA, "ಅನನ್ಯ", "ರಾವ್", "Kannada teacher");
        add(principalA, "अनन्या", "शर्मा", "Hindi teacher");
        assertThat(meena.get("candidate").get("stage").asText()).isEqualTo("APPLIED");
        assertThat(meena.get("candidate").get("nextStages").toString()).contains("SHORTLISTED", "REJECTED", "WITHDRAWN")
                .doesNotContain("JOINED");
        assertThat(meena.toString().toLowerCase()).doesNotContain("aadhaar");

        JsonNode all = body(principalA, get(HIRING + "/candidates"));
        assertThat(all.get("totalElements").asInt()).isEqualTo(3);
        assertThat(body(principalA, get(HIRING + "/candidates?q=ಅನನ್ಯ")).get("content").get(0).get("lastName").asText())
                .isEqualTo("ರಾವ್");
        assertThat(body(principalA, get(HIRING + "/candidates?q=hindi")).get("content").get(0).get("firstName").asText())
                .isEqualTo("अनन्या");
        assertThat(body(principalA, get(HIRING + "/candidates/counts")).get("byStage").get("APPLIED").asInt()).isEqualTo(3);

        Long columns = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                 WHERE table_name IN ('hiring_candidates', 'hiring_rounds') AND column_name ILIKE '%aadhaar%'""", Long.class);
        assertThat(columns).isZero();

        MockHttpServletResponse future = send(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Ravi", "K", "Clerk", LocalDate.now().plusDays(3).toString(), null)));
        assertThat(future.getStatus()).isEqualTo(422);
        MockHttpServletResponse noPhone = send(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"Ravi\",\"lastName\":\"K\",\"appliedFor\":\"Clerk\",\"staffType\":\"NON_TEACHING\",\"appliedOn\":\"2026-12-01\"}"));
        assertThat(noPhone.getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("stages move forward only (skipping is fine), or to Rejected or Withdrawn; Joined only by joining; final stays final")
    void stages() throws Exception {
        String id = id(add(principalA, "Meena", "Rao", "Mathematics teacher"));
        assertThat(stage(id, "INTERVIEW").getStatus()).as("Applied to Interview, skipping Shortlisted").isEqualTo(200);
        MockHttpServletResponse back = stage(id, "SHORTLISTED");
        assertThat(back.getStatus()).isEqualTo(422);
        assertThat(back.getContentAsString()).contains("cannot go from Interview to Shortlisted");
        MockHttpServletResponse joined = stage(id, "JOINED");
        assertThat(joined.getStatus()).isEqualTo(422);
        assertThat(joined.getContentAsString()).contains("joining step");
        assertThat(stage(id, "SELECTED").getStatus()).isEqualTo(200);
        assertThat(stage(id, "OFFER_SENT").getStatus()).isEqualTo(200);
        assertThat(stage(id, "WITHDRAWN").getStatus()).isEqualTo(200);
        MockHttpServletResponse after = stage(id, "SELECTED");
        assertThat(after.getStatus()).isEqualTo(422);
        assertThat(after.getContentAsString()).contains("final");
        assertThat(candidate(principalA, id).get("candidate").get("nextStages").size()).isZero();
    }

    @Test
    @DisplayName("two people change the same candidate: the second is told to reload, and nothing of theirs is saved")
    void editConflict() throws Exception {
        JsonNode added = add(principalA, "Meena", "Rao", "Mathematics teacher");
        String id = id(added);
        long seen = added.get("candidate").get("version").asLong();
        MockHttpServletResponse first = send(principalA, put(HIRING + "/candidates/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Meena", "Rao", "Science teacher", "2026-12-01", seen)));
        assertThat(first.getStatus()).as(first.getContentAsString()).isEqualTo(200);
        MockHttpServletResponse second = send(principalA, put(HIRING + "/candidates/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Meena", "Rao", "English teacher", "2026-12-01", seen)));
        assertThat(second.getStatus()).isEqualTo(409);
        assertThat(second.getContentAsString()).contains("Reload");
        assertThat(candidate(principalA, id).get("candidate").get("appliedFor").asText()).isEqualTo("Science teacher");

        MockHttpServletResponse staleStage = send(principalA, post(HIRING + "/candidates/" + id + "/stage")
                .contentType(MediaType.APPLICATION_JSON).content("{\"stage\":\"SHORTLISTED\",\"version\":" + seen + "}"));
        assertThat(staleStage.getStatus()).isEqualTo(409);
        assertThat(candidate(principalA, id).get("candidate").get("stage").asText()).isEqualTo("APPLIED");
    }

    @Test
    @DisplayName("deleted when asked (with its rounds); a joined candidate never")
    void deleting() throws Exception {
        String id = id(add(principalA, "Meena", "Rao", "Mathematics teacher"));
        body(principalA, post(HIRING + "/candidates/" + id + "/rounds").contentType(MediaType.APPLICATION_JSON).content(round("Demo lesson")), 201);
        assertThat(send(principalA, delete(HIRING + "/candidates/" + id)).getStatus()).isEqualTo(204);
        assertThat(send(principalA, get(HIRING + "/candidates/" + id)).getStatus()).isEqualTo(404);
        assertThat(count("hiring_rounds", schoolA)).isZero();

        String joined = id(add(principalA, "Ravi", "K", "Clerk"));
        linkJoined(joined, "Ravi");
        MockHttpServletResponse refused = send(principalA, delete(HIRING + "/candidates/" + joined));
        assertThat(refused.getStatus()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("kept");
    }

    @Test
    @DisplayName("interview rounds: added, changed and removed as a simple list; not once the candidate is final")
    void rounds() throws Exception {
        String id = id(add(principalA, "Meena", "Rao", "Mathematics teacher"));
        JsonNode one = body(principalA, post(HIRING + "/candidates/" + id + "/rounds").contentType(MediaType.APPLICATION_JSON)
                .content(round("Written test")), 201);
        body(principalA, post(HIRING + "/candidates/" + id + "/rounds").contentType(MediaType.APPLICATION_JSON)
                .content(round("Demo lesson")), 201);
        String roundId = one.get("rounds").get(0).get("id").asText();
        JsonNode changed = body(principalA, put(HIRING + "/rounds/" + roundId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"roundName\":\"Written test\",\"interviewer\":\"ಶ್ರೀ ರಾಮು\",\"heldOn\":\"2026-12-02\",\"result\":\"ON_HOLD\",\"notes\":\"Retake\"}"));
        assertThat(changed.get("rounds").size()).isEqualTo(2);
        assertThat(changed.get("rounds").get(0).get("result").asText()).isEqualTo("ON_HOLD");
        assertThat(changed.get("rounds").get(0).get("interviewer").asText()).isEqualTo("ಶ್ರೀ ರಾಮು");
        assertThat(body(principalA, delete(HIRING + "/rounds/" + roundId)).get("rounds").size()).isEqualTo(1);

        assertThat(stage(id, "REJECTED").getStatus()).isEqualTo(200);
        assertThat(send(principalA, post(HIRING + "/candidates/" + id + "/rounds").contentType(MediaType.APPLICATION_JSON)
                .content(round("Late round"))).getStatus()).isEqualTo(422);
    }

    @Test
    @DisplayName("after 12 months Rejected and Withdrawn go, with their rounds; Joined and recent ones stay; a dry run only counts")
    void retention() throws Exception {
        String oldRejected = id(add(principalA, "Old", "Rejected", "Clerk"));
        String oldWithdrawn = id(add(principalA, "Old", "Withdrawn", "Clerk"));
        String recentRejected = id(add(principalA, "Recent", "Rejected", "Clerk"));
        String oldJoined = id(add(principalA, "Old", "Joined", "Clerk"));
        String otherSchool = id(add(principalB, "Other", "School", "Clerk"));
        body(principalA, post(HIRING + "/candidates/" + oldRejected + "/rounds").contentType(MediaType.APPLICATION_JSON).content(round("Written test")), 201);
        LocalDate longAgo = LocalDate.now().minusMonths(13);
        backdate(schoolA, oldRejected, "REJECTED", longAgo);
        backdate(schoolA, oldWithdrawn, "WITHDRAWN", longAgo);
        backdate(schoolA, recentRejected, "REJECTED", LocalDate.now().minusMonths(11));
        backdate(schoolA, oldJoined, "SELECTED", longAgo);
        linkJoined(oldJoined, "Oldjoined");
        fixture.run(schoolA, () -> jdbc.update("UPDATE hiring_candidates SET stage_on = ? WHERE uuid = ?", longAgo, UUID.fromString(oldJoined)));
        backdate(schoolB, otherSchool, "REJECTED", longAgo);

        assertThat(retention.runFor(schoolA.id(), true)).as("dry run").isEqualTo(2);
        assertThat(count("hiring_candidates", schoolA)).as("a dry run removes nothing").isEqualTo(4);

        assertThat(retention.runFor(schoolA.id(), false)).isEqualTo(2);
        assertThat(count("hiring_candidates", schoolA)).isEqualTo(2);
        assertThat(count("hiring_rounds", schoolA)).isZero();
        assertThat(send(principalA, get(HIRING + "/candidates/" + oldJoined)).getStatus()).isEqualTo(200);
        assertThat(send(principalA, get(HIRING + "/candidates/" + recentRejected)).getStatus()).isEqualTo(200);
        assertThat(count("hiring_candidates", schoolB)).as("another school's run is its own").isEqualTo(1);
        assertThat(retention.runFor(schoolA.id(), false)).isZero();
    }

    @Test
    @DisplayName("the school wall: another school sees and changes nothing")
    void schoolWall() throws Exception {
        String id = id(add(principalA, "Meena", "Rao", "Mathematics teacher"));
        assertThat(send(principalB, get(HIRING + "/candidates/" + id)).getStatus()).isEqualTo(404);
        assertThat(body(principalB, get(HIRING + "/candidates")).get("totalElements").asInt()).isZero();
        assertThat(send(principalB, delete(HIRING + "/candidates/" + id)).getStatus()).isEqualTo(404);
        assertThat(send(principalB, post(HIRING + "/candidates/" + id + "/rounds").contentType(MediaType.APPLICATION_JSON)
                .content(round("Written test"))).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("the switches: off for every admin, even a school's first, until the principal turns Hiring on; then the campus limit")
    void switchesAndCampus() throws Exception {
        assertThat(AdminFeature.everything()).doesNotContain(AdminFeature.HIRING, AdminFeature.HIRING_PAY);
        assertThat(AdminFeature.PRINCIPAL_TURNS_ON).contains(AdminFeature.HIRING, AdminFeature.HIRING_PAY);
        assertThat(send(adminA, get(HIRING + "/candidates")).getStatus()).isEqualTo(403);

        UUID north = campus("North");
        UUID south = campus("South");
        String northOne = id(body(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Nita", "North", "Clerk", "2026-12-01", null, north)), 201));
        String southOne = id(body(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Sita", "South", "Clerk", "2026-12-01", null, south)), 201));

        Long branch = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        UUID branchUuid = tx.execute(s -> userRepository.findById(branch).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.removeAll(AdminFeature.WHOLE_SCHOOL);
        on.add(AdminFeature.HIRING);
        TenantContext.runAs(schoolA.id(), () -> access.change(branchUuid, on, north));
        TenantContext.clear();

        JsonNode seen = body(branch, get(HIRING + "/candidates"));
        assertThat(seen.get("totalElements").asInt()).isEqualTo(1);
        assertThat(seen.get("content").get(0).get("firstName").asText()).isEqualTo("Nita");
        assertThat(send(branch, get(HIRING + "/candidates/" + southOne)).getStatus()).isEqualTo(404);
        assertThat(send(branch, delete(HIRING + "/candidates/" + southOne)).getStatus()).isEqualTo(404);
        JsonNode theirs = add(branch, "Bina", "Branch", "Clerk");
        assertThat(theirs.get("candidate").get("campusId").asText()).as("their own campus").isEqualTo(north.toString());
        assertThat(send(branch, get(HIRING + "/candidates/" + northOne)).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("read-only mode: candidates can be seen, not added or changed")
    void readOnly() throws Exception {
        String id = id(add(principalA, "Meena", "Rao", "Mathematics teacher"));
        tx.executeWithoutResult(s -> jdbc.update(
                "UPDATE schools SET status = 'TRIAL', trial_ends_at = NOW() - INTERVAL '40 days', paid_until = NULL WHERE id = ?",
                schoolA.id()));
        assertThat(send(principalA, get(HIRING + "/candidates/" + id)).getStatus()).isEqualTo(200);
        MockHttpServletResponse refused = send(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Ravi", "K", "Clerk", "2026-12-01", null)));
        assertThat(refused.getStatus()).isBetween(400, 499);
        assertThat(refused.getContentAsString()).contains("read-only");
        assertThat(stage(id, "SHORTLISTED").getStatus()).isBetween(400, 499);
    }

    // =====================================================================

    private JsonNode add(Long user, String first, String last, String post) throws Exception {
        return body(user, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate(first, last, post, "2026-12-01", null)), 201);
    }

    private String candidate(String first, String last, String post, String appliedOn, Long version) {
        return candidate(first, last, post, appliedOn, version, null);
    }

    private String candidate(String first, String last, String post, String appliedOn, Long version, UUID campus) {
        return "{\"firstName\":\"" + first + "\",\"lastName\":\"" + last + "\",\"phone\":\"+919845000111\","
                + "\"appliedFor\":\"" + post + "\",\"staffType\":\"TEACHING\",\"appliedOn\":\"" + appliedOn + "\"" + ",\"consentHow\":\"IN_PERSON\""
                + (campus == null ? "" : ",\"campusId\":\"" + campus + "\"")
                + (version == null ? "" : ",\"version\":" + version) + "}";
    }

    private String round(String name) {
        return "{\"roundName\":\"" + name + "\",\"interviewer\":\"Principal\",\"heldOn\":\"2026-12-02\",\"result\":\"PASSED\"}";
    }

    private MockHttpServletResponse stage(String id, String stage) throws Exception {
        long version = candidate(principalA, id).get("candidate").get("version").asLong();
        return send(principalA, post(HIRING + "/candidates/" + id + "/stage").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"" + stage + "\",\"version\":" + version + "}"));
    }

    private JsonNode candidate(Long user, String id) throws Exception {
        return body(user, get(HIRING + "/candidates/" + id));
    }

    private static String id(JsonNode detail) {
        return detail.get("candidate").get("id").asText();
    }

    private void backdate(SchoolRef school, String id, String stage, LocalDate on) {
        fixture.run(school, () -> jdbc.update(
                "UPDATE hiring_candidates SET stage = ?, stage_on = ?, applied_on = LEAST(applied_on, ?) WHERE uuid = ?",
                stage, on, on, UUID.fromString(id)));
    }

    /** Joined, as the joining step leaves it (V84: Joined exactly when linked to a staff record). */
    private void linkJoined(String id, String first) {
        Long userId = fixture.teacher(schoolA, first);
        fixture.run(schoolA, () -> jdbc.update(
                "UPDATE hiring_candidates SET stage = 'JOINED', staff_id = (SELECT id FROM staff WHERE user_id = ?) WHERE uuid = ?",
                userId, UUID.fromString(id)));
    }

    private Long count(String table, SchoolRef school) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class)));
    }

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        fixture.run(schoolA, () -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, schoolA.id(), name, (name + id.toString().substring(0, 6)).toUpperCase()));
        return id;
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
