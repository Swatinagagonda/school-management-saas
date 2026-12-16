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
import org.springframework.dao.DataIntegrityViolationException;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Staff hiring, step H3 (owner, 2026-12-16, V84): joining. Only from Offer sent; the staff form comes filled from the
 * candidate; one save makes the staff record and marks the candidate Joined; once only, even at the same moment; the
 * salary only from someone who may set salaries; the school wall, the campus limit and read-only mode.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff hiring: joining")
class HiringJoinTest {

    private static final String HIRING = "/api/v1/hiring";
    /** Offered for today, so the staff record's joining date (never in the future) can be today. */
    private static final String JOINING = LocalDate.now().toString();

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

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        schoolA = fixture.school("Joining A");
        schoolB = fixture.school("Joining B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("only from Offer sent; the form comes filled from the candidate and the offer; one save makes the staff record")
    void joining() throws Exception {
        String early = candidate(principalA, "Ravi", "K");
        assertThat(send(principalA, get(HIRING + "/candidates/" + early + "/join-form")).getStatus()).isEqualTo(422);
        stage(principalA, early, "SELECTED");
        MockHttpServletResponse selected = join(principalA, early, staff("Ravi", "K", null));
        assertThat(selected.getStatus()).as("Selected is not enough").isEqualTo(422);
        assertThat(selected.getContentAsString()).contains("after the offer letter");

        String id = offerSent(principalA, "ಅನನ್ಯ", "ರಾವ್");
        JsonNode form = body(principalA, get(HIRING + "/candidates/" + id + "/join-form"));
        assertThat(form.get("firstName").asText()).isEqualTo("ಅನನ್ಯ");
        assertThat(form.get("lastName").asText()).isEqualTo("ರಾವ್");
        assertThat(form.get("designation").asText()).isEqualTo("Kannada teacher");
        assertThat(form.get("phone").asText()).isEqualTo("+919845000111");
        assertThat(form.get("staffType").asText()).isEqualTo("TEACHING");
        assertThat(form.get("joiningDate").asText()).as("from the offer letter").isEqualTo(JOINING);
        // A joining date in the future is refused, as on any staff record.
        MockHttpServletResponse future = join(principalA, id, staff("ಅನನ್ಯ", "ರಾವ್", null).replace(JOINING, LocalDate.now().plusDays(5).toString()));
        assertThat(future.getStatus()).isEqualTo(400);
        assertThat(future.getContentAsString()).contains("cannot be in the future");
        assertThat(form.get("basicSalary").decimalValue()).as("the principal sees the pay and sets salaries").isEqualByComparingTo("45000");

        long staffBefore = staffCount(schoolA);
        JsonNode joined = joined(principalA, id, staff("ಅನನ್ಯ", "ರಾವ್", "45000"));
        assertThat(joined.get("candidate").get("stage").asText()).isEqualTo("JOINED");
        assertThat(joined.get("candidate").get("staffNumber").asText()).startsWith("EMP");
        String staffId = joined.get("candidate").get("staffId").asText();
        assertThat(staffCount(schoolA)).isEqualTo(staffBefore + 1);
        JsonNode record = body(principalA, get("/api/v1/staff/" + staffId));
        assertThat(record.get("firstName").asText()).isEqualTo("ಅನನ್ಯ");
        assertThat(record.get("designation").asText()).isEqualTo("Kannada teacher");
        assertThat(salaryOf(staffId)).isEqualByComparingTo("45000");

        // Joined is final: no changes, no delete, no stage, and the 12-month removal never takes them.
        assertThat(send(principalA, put(HIRING + "/candidates/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"X\",\"lastName\":\"Y\",\"phone\":\"+919845000111\",\"appliedFor\":\"Z\","
                        + "\"staffType\":\"TEACHING\",\"appliedOn\":\"2026-12-01\",\"version\":" + version(principalA, id) + "}"))
                .getStatus()).isEqualTo(422);
        assertThat(send(principalA, delete(HIRING + "/candidates/" + id)).getStatus()).isEqualTo(422);
        assertThat(send(principalA, post(HIRING + "/candidates/" + id + "/stage").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"WITHDRAWN\",\"version\":" + version(principalA, id) + "}")).getStatus()).isEqualTo(422);
        fixture.run(schoolA, () -> jdbc.update("UPDATE hiring_candidates SET applied_on = CURRENT_DATE - 900, stage_on = CURRENT_DATE - 800 WHERE uuid = ?", UUID.fromString(id)));
        retention.runFor(schoolA.id(), false);
        assertThat(send(principalA, get(HIRING + "/candidates/" + id)).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("once only: again afterwards, or two at the same moment, makes one staff record; the database holds the rule")
    void onceOnly() throws Exception {
        String id = offerSent(principalA, "Meena", "Rao");
        long before = staffCount(schoolA);
        long v = version(principalA, id);
        List<Future<MockHttpServletResponse>> done = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        for (int i = 0; i < 2; i++) {
            done.add(pool.submit(() -> {
                go.await();
                return send(principalA, post(HIRING + "/candidates/" + id + "/join").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staff\":" + staff("Meena", "Rao", null) + ",\"version\":" + v + "}"));
            }));
        }
        go.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<MockHttpServletResponse> f : done) {
            statuses.add(f.get(60, TimeUnit.SECONDS).getStatus());
        }
        pool.shutdown();
        assertThat(statuses).containsExactlyInAnyOrder(201, 422);
        assertThat(staffCount(schoolA)).as("exactly one staff record").isEqualTo(before + 1);

        MockHttpServletResponse again = join(principalA, id, staff("Meena", "Rao", null));
        assertThat(again.getStatus()).isEqualTo(422);
        assertThat(again.getContentAsString()).contains("already joined");

        // The database: never Joined without a staff record, and one staff record to one candidate.
        String other = offerSent(principalA, "Ravi", "K");
        assertThatThrownBy(() -> fixture.run(schoolA, () -> jdbc.update(
                "UPDATE hiring_candidates SET stage = 'JOINED' WHERE uuid = ?", UUID.fromString(other))))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> fixture.run(schoolA, () -> jdbc.update("""
                UPDATE hiring_candidates SET stage = 'JOINED',
                       staff_id = (SELECT staff_id FROM hiring_candidates WHERE uuid = ?) WHERE uuid = ?""",
                UUID.fromString(id), UUID.fromString(other))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("the salary: filled from the offer only for pay and salary access; kept only from someone who may set salaries")
    void salary() throws Exception {
        String id = offerSent(principalA, "Meena", "Rao");
        Long admin = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        UUID adminUuid = tx.execute(s -> userRepository.findById(admin).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.remove(AdminFeature.STAFF_SALARY);
        on.add(AdminFeature.HIRING);
        TenantContext.runAs(schoolA.id(), () -> access.change(adminUuid, on, null));
        TenantContext.clear();

        JsonNode form = body(admin, get(HIRING + "/candidates/" + id + "/join-form"));
        assertThat(form.path("basicSalary").isMissingNode() || form.get("basicSalary").isNull()).isTrue();
        JsonNode joined = joined(admin, id, staff("Meena", "Rao", "99000"));
        assertThat(salaryOf(joined.get("candidate").get("staffId").asText())).as("not theirs to set").isNull();
    }

    @Test
    @DisplayName("the school wall, the campus limit, the switch and read-only mode")
    void wallCampusReadOnly() throws Exception {
        String id = offerSent(principalA, "Meena", "Rao");
        assertThat(send(principalB, get(HIRING + "/candidates/" + id + "/join-form")).getStatus()).isEqualTo(404);
        assertThat(join(principalB, id, staff("Meena", "Rao", null)).getStatus()).isEqualTo(404);

        Long plainAdmin = ready(fixture.adminId(schoolA));
        assertThat(join(plainAdmin, id, staff("Meena", "Rao", null)).getStatus()).as("Hiring switched off").isEqualTo(403);

        UUID north = campus("North");
        UUID south = campus("South");
        fixture.run(schoolA, () -> jdbc.update(
                "UPDATE hiring_candidates SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE uuid = ?", south, UUID.fromString(id)));
        Long branch = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        UUID branchUuid = tx.execute(s -> userRepository.findById(branch).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.removeAll(AdminFeature.WHOLE_SCHOOL);
        on.add(AdminFeature.HIRING);
        TenantContext.runAs(schoolA.id(), () -> access.change(branchUuid, on, north));
        TenantContext.clear();
        assertThat(join(branch, id, staff("Meena", "Rao", null)).getStatus()).as("South's candidate").isEqualTo(404);

        tx.executeWithoutResult(s -> jdbc.update(
                "UPDATE schools SET status = 'TRIAL', trial_ends_at = NOW() - INTERVAL '40 days', paid_until = NULL WHERE id = ?",
                schoolA.id()));
        MockHttpServletResponse refused = join(principalA, id, staff("Meena", "Rao", null));
        assertThat(refused.getStatus()).isBetween(400, 499);
        assertThat(refused.getContentAsString()).contains("read-only");
    }

    // =====================================================================

    /** Added, Selected, pay 45,000, and an offer letter issued: Offer sent. */
    private String offerSent(Long user, String first, String last) throws Exception {
        String id = candidate(user, first, last);
        stage(user, id, "SELECTED");
        body(user, put(HIRING + "/candidates/" + id + "/pay").contentType(MediaType.APPLICATION_JSON)
                .content("{\"offeredPay\":45000,\"version\":" + version(user, id) + "}"));
        body(user, post(HIRING + "/candidates/" + id + "/offer").contentType(MediaType.APPLICATION_JSON)
                .content("{\"joiningOn\":\"" + JOINING + "\",\"version\":" + version(user, id) + "}"), 201);
        return id;
    }

    private String candidate(Long user, String first, String last) throws Exception {
        String post = first.equals("ಅನನ್ಯ") ? "Kannada teacher" : "Mathematics teacher";
        return body(user, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"" + first + "\",\"lastName\":\"" + last + "\",\"phone\":\"+919845000111\","
                        + "\"appliedFor\":\"" + post + "\",\"staffType\":\"TEACHING\",\"appliedOn\":\"2026-12-01\",\"consentHow\":\"IN_PERSON\"}"), 201)
                .get("candidate").get("id").asText();
    }

    private String staff(String first, String last, String salary) {
        return "{\"firstName\":\"" + first + "\",\"lastName\":\"" + last + "\",\"gender\":\"FEMALE\",\"phone\":\"+919845000111\","
                + "\"designation\":\"" + (first.equals("ಅನನ್ಯ") ? "Kannada teacher" : "Mathematics teacher") + "\","
                + "\"staffType\":\"TEACHING\",\"joiningDate\":\"" + JOINING + "\""
                + (salary == null ? "" : ",\"basicSalary\":" + salary) + "}";
    }

    private MockHttpServletResponse join(Long user, String id, String staff) throws Exception {
        long v = send(user, get(HIRING + "/candidates/" + id)).getStatus() == 200 ? version(user, id) : 0;
        return send(user, post(HIRING + "/candidates/" + id + "/join").contentType(MediaType.APPLICATION_JSON)
                .content("{\"staff\":" + staff + ",\"version\":" + v + "}"));
    }

    private JsonNode joined(Long user, String id, String staff) throws Exception {
        MockHttpServletResponse reply = join(user, id, staff);
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(201);
        return json.readTree(reply.getContentAsString());
    }

    private long version(Long user, String id) throws Exception {
        return body(user, get(HIRING + "/candidates/" + id)).get("candidate").get("version").asLong();
    }

    private void stage(Long user, String id, String stage) throws Exception {
        body(user, post(HIRING + "/candidates/" + id + "/stage").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"" + stage + "\",\"version\":" + version(user, id) + "}"));
    }

    private long staffCount(SchoolRef school) {
        Long n = TenantContext.runAs(school.id(), () -> tx.execute(s -> jdbc.queryForObject("SELECT COUNT(*) FROM staff", Long.class)));
        return n == null ? 0 : n;
    }

    private BigDecimal salaryOf(String staffId) {
        return TenantContext.runAs(schoolA.id(), () -> tx.execute(s -> jdbc.queryForObject(
                "SELECT basic_salary FROM staff WHERE uuid = ?", BigDecimal.class, UUID.fromString(staffId))));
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
