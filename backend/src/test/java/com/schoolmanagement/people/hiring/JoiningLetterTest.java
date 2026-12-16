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
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Staff hiring, step H4 (owner, 2026-12-16): the joining letter. For any staff member working here now, whether or not
 * they came through hiring; no pay; serials JOIN-YYYY-0001 that never repeat; a reprint is the same letter; Kannada and
 * Hindi names; the switch, the school wall, the campus limit and read-only mode.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff hiring: joining letters")
class JoiningLetterTest {

    private static final String HIRING = "/api/v1/hiring";
    private static final String YEAR = String.valueOf(LocalDate.now().getYear());
    private static final String LINES = "{\"reportingTo\":\"The Principal\",\"workingHours\":\"8:30 am to 3:30 pm\","
            + "\"note\":\"Please collect your ID card from the office.\"}";

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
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
        schoolA = fixture.school("Joining letters A");
        schoolB = fixture.school("Joining letters B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("for staff who never came through hiring: the letter, with no pay; a new version a new serial; reprints match")
    void anyStaff() throws Exception {
        String staff = staffMember(schoolA, "Meena");
        JsonNode issued = body(principalA, post(HIRING + "/staff/" + staff + "/joining-letter")
                .contentType(MediaType.APPLICATION_JSON).content(LINES), 201);
        assertThat(issued.get(0).get("serial").asText()).isEqualTo("JOIN-" + YEAR + "-0001");
        assertThat(issued.get(0).get("kind").asText()).isEqualTo("JOINING");
        String letter = issued.get(0).get("id").asText();

        MockHttpServletResponse pdf = send(principalA, get(HIRING + "/letters/" + letter + "/pdf"));
        assertThat(pdf.getStatus()).isEqualTo(200);
        String text = text(pdf.getContentAsByteArray());
        String number = numberOf(staff);
        assertThat(text).contains("JOINING LETTER", "JOIN-" + YEAR + "-0001", "Meena Teacher", "Employee No.: " + number,
                "Subject: Joining as Teacher", "The Principal", "8:30 am to 3:30 pm", "Please collect your ID card from the office.",
                "Principal").doesNotContain("Rs.").doesNotContainIgnoringCase("aadhaar");

        // The designation changes afterwards: the reprint is the letter as issued.
        fixture.run(schoolA, () -> jdbc.update("UPDATE staff SET designation = 'Head teacher' WHERE uuid = ?", UUID.fromString(staff)));
        // The "Printed on" line carries the minute of printing, so it is left out.
        assertThat(withoutPrintedOn(text(send(principalA, get(HIRING + "/letters/" + letter + "/pdf")).getContentAsByteArray())))
                .isEqualTo(withoutPrintedOn(text));

        JsonNode again = body(principalA, post(HIRING + "/staff/" + staff + "/joining-letter")
                .contentType(MediaType.APPLICATION_JSON).content("{}"), 201);
        assertThat(again.size()).isEqualTo(2);
        assertThat(again.get(0).get("serial").asText()).isEqualTo("JOIN-" + YEAR + "-0002");
        assertThat(body(principalA, get(HIRING + "/staff/" + staff + "/letters")).size()).isEqualTo(2);
    }

    @Test
    @DisplayName("for someone who joined through hiring: linked to their candidate, listed on both pages with the offer letter")
    void fromHiring() throws Exception {
        String candidate = body(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"अनन्या\",\"lastName\":\"शर्मा\",\"phone\":\"+919845000111\",\"appliedFor\":\"Hindi teacher\","
                        + "\"staffType\":\"TEACHING\",\"appliedOn\":\"2026-12-01\",\"consentHow\":\"IN_PERSON\"}"), 201).get("candidate").get("id").asText();
        stage(candidate, "SELECTED");
        body(principalA, put(HIRING + "/candidates/" + candidate + "/pay").contentType(MediaType.APPLICATION_JSON)
                .content("{\"offeredPay\":40000,\"version\":" + version(candidate) + "}"), 200);
        String today = LocalDate.now().toString();
        body(principalA, post(HIRING + "/candidates/" + candidate + "/offer").contentType(MediaType.APPLICATION_JSON)
                .content("{\"joiningOn\":\"" + today + "\",\"version\":" + version(candidate) + "}"), 201);
        String staff = body(principalA, post(HIRING + "/candidates/" + candidate + "/join").contentType(MediaType.APPLICATION_JSON)
                .content("{\"staff\":{\"firstName\":\"अनन्या\",\"lastName\":\"शर्मा\",\"gender\":\"FEMALE\",\"phone\":\"+919845000111\","
                        + "\"designation\":\"Hindi teacher\",\"staffType\":\"TEACHING\",\"joiningDate\":\"" + today + "\"},"
                        + "\"version\":" + version(candidate) + "}"), 201).get("candidate").get("staffId").asText();

        JsonNode letters = body(principalA, post(HIRING + "/staff/" + staff + "/joining-letter")
                .contentType(MediaType.APPLICATION_JSON).content("{}"), 201);
        assertThat(letters.size()).as("the offer letter and the joining letter").isEqualTo(2);
        JsonNode onCandidate = body(principalA, get(HIRING + "/candidates/" + candidate)).get("letters");
        assertThat(onCandidate.size()).isEqualTo(2);
        String joining = letters.get(0).get("kind").asText().equals("JOINING") ? letters.get(0).get("id").asText() : letters.get(1).get("id").asText();
        byte[] pdf = send(principalA, get(HIRING + "/letters/" + joining + "/pdf")).getContentAsByteArray();
        assertThat(text(pdf)).contains("Hindi teacher");
        try (PDDocument d = Loader.loadPDF(pdf)) {
            for (var x : d.getPage(0).getResources().getXObjectNames()) {
                assertThat(d.getPage(0).getResources().getXObject(x))
                        .isNotInstanceOf(org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject.class);
            }
        }
    }

    @Test
    @DisplayName("only for someone working here now; serials never repeat, even at the same moment")
    void rulesAndSerials() throws Exception {
        String left = staffMember(schoolA, "Ravi");
        fixture.run(schoolA, () -> jdbc.update("UPDATE staff SET status = 'SUSPENDED' WHERE uuid = ?", UUID.fromString(left)));
        MockHttpServletResponse refused = send(principalA, post(HIRING + "/staff/" + left + "/joining-letter")
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        assertThat(refused.getStatus()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("working here now");

        List<String> staff = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            staff.add(staffMember(schoolA, "Same" + i));
        }
        ExecutorService pool = Executors.newFixedThreadPool(staff.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> done = new ArrayList<>();
        for (String s : staff) {
            done.add(pool.submit(() -> {
                go.await();
                return send(principalA, post(HIRING + "/staff/" + s + "/joining-letter").contentType(MediaType.APPLICATION_JSON).content("{}"));
            }));
        }
        go.countDown();
        List<String> serials = new ArrayList<>();
        for (Future<MockHttpServletResponse> f : done) {
            MockHttpServletResponse reply = f.get(60, TimeUnit.SECONDS);
            assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(201);
            serials.add(json.readTree(reply.getContentAsString()).get(0).get("serial").asText());
        }
        pool.shutdown();
        assertThat(serials).containsExactlyInAnyOrder("JOIN-" + YEAR + "-0001", "JOIN-" + YEAR + "-0002",
                "JOIN-" + YEAR + "-0003", "JOIN-" + YEAR + "-0004");
    }

    @Test
    @DisplayName("the switch, the school wall, the campus limit and read-only mode (reprint yes, issue no)")
    void wallCampusReadOnly() throws Exception {
        String staff = staffMember(schoolA, "Meena");
        String letter = body(principalA, post(HIRING + "/staff/" + staff + "/joining-letter")
                .contentType(MediaType.APPLICATION_JSON).content("{}"), 201).get(0).get("id").asText();
        assertThat(send(principalB, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).isEqualTo(404);
        assertThat(send(principalB, post(HIRING + "/staff/" + staff + "/joining-letter")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).getStatus()).isEqualTo(404);
        Long plainAdmin = ready(fixture.adminId(schoolA));
        assertThat(send(plainAdmin, get(HIRING + "/staff/" + staff + "/letters")).getStatus()).as("Hiring switched off").isEqualTo(403);

        UUID north = campus("North");
        UUID south = campus("South");
        fixture.run(schoolA, () -> jdbc.update(
                "UPDATE staff SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE uuid = ?", south, UUID.fromString(staff)));
        Long branch = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        UUID branchUuid = tx.execute(s -> userRepository.findById(branch).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.removeAll(AdminFeature.WHOLE_SCHOOL);
        on.add(AdminFeature.HIRING);
        TenantContext.runAs(schoolA.id(), () -> access.change(branchUuid, on, north));
        TenantContext.clear();
        assertThat(send(branch, post(HIRING + "/staff/" + staff + "/joining-letter")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).getStatus()).as("South's staff").isEqualTo(404);
        assertThat(send(branch, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).isEqualTo(404);

        tx.executeWithoutResult(s -> jdbc.update(
                "UPDATE schools SET status = 'TRIAL', trial_ends_at = NOW() - INTERVAL '40 days', paid_until = NULL WHERE id = ?",
                schoolA.id()));
        assertThat(send(principalA, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).as("reprint").isEqualTo(200);
        MockHttpServletResponse refused = send(principalA, post(HIRING + "/staff/" + staff + "/joining-letter")
                .contentType(MediaType.APPLICATION_JSON).content("{}"));
        assertThat(refused.getStatus()).isBetween(400, 499);
        assertThat(refused.getContentAsString()).contains("read-only");
    }

    // =====================================================================

    /** A staff member added the usual way (not through hiring); their staff id. */
    private String staffMember(SchoolRef school, String first) {
        Long userId = fixture.teacher(school, first);
        return TenantContext.runAs(school.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT uuid FROM staff WHERE user_id = ?", UUID.class, userId))).toString();
    }

    private String numberOf(String staffId) {
        return TenantContext.runAs(schoolA.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT employee_number FROM staff WHERE uuid = ?", String.class, UUID.fromString(staffId))));
    }

    private long version(String id) throws Exception {
        return body(principalA, get(HIRING + "/candidates/" + id)).get("candidate").get("version").asLong();
    }

    private void stage(String id, String stage) throws Exception {
        body(principalA, post(HIRING + "/candidates/" + id + "/stage").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"" + stage + "\",\"version\":" + version(id) + "}"));
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(d);
        }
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

    /** The letter's text without the "Printed on ..." line, which depends on the clock. */
    private static String withoutPrintedOn(String text) {
        return text.replaceAll("(?m)^Printed on .*$", "");
    }
}
