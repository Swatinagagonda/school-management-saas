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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Staff hiring, step H5 (owner, 2026-12-16, V85): the experience certificate and the last working day. From the real
 * staff record: "is working with us ... since" or "worked with us ... from ... to"; Resigned and Terminated alike; no
 * reason for leaving; serials EXP-YYYY-0001 that never repeat; a reprint is the same; the school wall, the campus limit
 * and read-only mode.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff hiring: experience certificates and the last working day")
class ExperienceCertificateTest {

    private static final String HIRING = "/api/v1/hiring";
    private static final String YEAR = String.valueOf(LocalDate.now().getYear());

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
        schoolA = fixture.school("Experience A");
        schoolB = fixture.school("Experience B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("someone working here: \"is working with us ... since\", how long, the school's own line; no pay")
    void working() throws Exception {
        String staff = staffMember("Meena");
        JsonNode issued = body(principalA, certificate(staff, "{\"note\":\"Their work and conduct were found satisfactory.\"}"), 201);
        assertThat(issued.get(0).get("serial").asText()).isEqualTo("EXP-" + YEAR + "-0001");
        String text = text(pdf(issued.get(0).get("id").asText()));
        assertThat(text).contains("EXPERIENCE CERTIFICATE", "TO WHOM IT MAY CONCERN", "Meena Teacher", "is working with",
                "as Teacher since 01-04-2020", "a period of", "Their work and conduct were found satisfactory.", "Principal")
                .doesNotContain("Rs.").doesNotContain("worked with").doesNotContainIgnoringCase("aadhaar");
    }

    @Test
    @DisplayName("leaving asks for the last working day: kept for Resigned and Terminated, never before joining, cleared on return")
    void lastWorkingDay() throws Exception {
        String staff = staffMember("Ravi");
        MockHttpServletResponse before = status(staff, "RESIGNED", "2019-01-01");
        assertThat(before.getStatus()).isEqualTo(422);
        assertThat(before.getContentAsString()).contains("before the joining date");

        JsonNode resigned = body(principalA, statusRequest(staff, "RESIGNED", "2026-03-31"));
        assertThat(resigned.get("leftOn").asText()).isEqualTo("2026-03-31");
        JsonNode corrected = body(principalA, statusRequest(staff, "RESIGNED", "2026-04-15"));
        assertThat(corrected.get("leftOn").asText()).as("the same status only sets the date").isEqualTo("2026-04-15");
        JsonNode back = body(principalA, statusRequest(staff, "ACTIVE", null));
        assertThat(back.path("leftOn").isMissingNode() || back.get("leftOn").isNull()).as("cleared on return").isTrue();
        JsonNode terminated = body(principalA, statusRequest(staff, "TERMINATED", null));
        assertThat(terminated.get("leftOn").asText()).as("today when not given").isEqualTo(LocalDate.now().toString());

        // The database: never a last working day before joining, and none while someone works here.
        assertThatThrownBy(() -> fixture.run(schoolA, () -> jdbc.update(
                "UPDATE staff SET left_on = DATE '2019-01-01' WHERE uuid = ?", UUID.fromString(staff))))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> fixture.run(schoolA, () -> jdbc.update(
                "UPDATE staff SET status = 'ACTIVE' WHERE uuid = ?", UUID.fromString(staff))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("someone who left, Resigned or Terminated: \"worked with us ... from ... to\", no reason; a reprint is the same after they return")
    void left() throws Exception {
        String resigned = staffMember("Ravi");
        body(principalA, statusRequest(resigned, "RESIGNED", "2026-03-31"));
        String letter = body(principalA, certificate(resigned, "{}"), 201).get(0).get("id").asText();
        String text = text(pdf(letter));
        assertThat(text).contains("worked with", "as Teacher from 01-04-2020 to 31-03-2026", "a period of 6 years",
                "Last working day", "31-03-2026").doesNotContain("is working with").doesNotContainIgnoringCase("resign");

        body(principalA, statusRequest(resigned, "ACTIVE", null));
        // The "Printed on" line carries the minute of printing, so it is left out: a reprint a minute later is the same letter.
        assertThat(withoutPrintedOn(text(pdf(letter)))).as("the letter as issued").isEqualTo(withoutPrintedOn(text));

        String terminated = staffMember("Kiran");
        body(principalA, statusRequest(terminated, "TERMINATED", "2026-06-30"));
        assertThat(text(pdf(body(principalA, certificate(terminated, "{}"), 201).get(0).get("id").asText())))
                .contains("worked with", "to 30-06-2026").doesNotContainIgnoringCase("terminat");

        String suspended = staffMember("Lata");
        body(principalA, statusRequest(suspended, "SUSPENDED", null));
        MockHttpServletResponse refused = send(principalA, certificate(suspended, "{}"));
        assertThat(refused.getStatus()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("suspended");
    }

    @Test
    @DisplayName("serials never repeat, even at the same moment; Kannada and Hindi names print")
    void serialsAndScripts() throws Exception {
        List<String> staff = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            staff.add(staffMember("Same" + i));
        }
        ExecutorService pool = Executors.newFixedThreadPool(staff.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> done = new ArrayList<>();
        for (String s : staff) {
            done.add(pool.submit(() -> {
                go.await();
                return send(principalA, certificate(s, "{}"));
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
        assertThat(serials).containsExactlyInAnyOrder("EXP-" + YEAR + "-0001", "EXP-" + YEAR + "-0002",
                "EXP-" + YEAR + "-0003", "EXP-" + YEAR + "-0004");

        for (String[] name : new String[][] {{"ಅನನ್ಯ", "ರಾವ್"}, {"अनन्या", "शर्मा"}}) {
            String s = staffMember("Script" + name[1].length());
            fixture.run(schoolA, () -> jdbc.update("UPDATE staff SET first_name = ?, last_name = ? WHERE uuid = ?",
                    name[0], name[1], UUID.fromString(s)));
            byte[] pdf = pdf(body(principalA, certificate(s, "{}"), 201).get(0).get("id").asText());
            try (PDDocument d = Loader.loadPDF(pdf)) {
                assertThat(d.getNumberOfPages()).isEqualTo(1);
                for (var x : d.getPage(0).getResources().getXObjectNames()) {
                    assertThat(d.getPage(0).getResources().getXObject(x))
                            .isNotInstanceOf(org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject.class);
                }
            }
        }
    }

    @Test
    @DisplayName("the switch, the school wall, the campus limit and read-only mode (reprint yes, issue no)")
    void wallCampusReadOnly() throws Exception {
        String staff = staffMember("Meena");
        String letter = body(principalA, certificate(staff, "{}"), 201).get(0).get("id").asText();
        assertThat(send(principalB, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).isEqualTo(404);
        assertThat(send(principalB, certificate(staff, "{}")).getStatus()).isEqualTo(404);
        Long plainAdmin = ready(fixture.adminId(schoolA));
        assertThat(send(plainAdmin, certificate(staff, "{}")).getStatus()).as("Hiring switched off").isEqualTo(403);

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
        assertThat(send(branch, certificate(staff, "{}")).getStatus()).as("South's staff").isEqualTo(404);

        tx.executeWithoutResult(s -> jdbc.update(
                "UPDATE schools SET status = 'TRIAL', trial_ends_at = NOW() - INTERVAL '40 days', paid_until = NULL WHERE id = ?",
                schoolA.id()));
        assertThat(send(principalA, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).as("reprint").isEqualTo(200);
        MockHttpServletResponse refused = send(principalA, certificate(staff, "{}"));
        assertThat(refused.getStatus()).isBetween(400, 499);
        assertThat(refused.getContentAsString()).contains("read-only");
    }

    // =====================================================================

    private String staffMember(String first) {
        Long userId = fixture.teacher(schoolA, first);
        return TenantContext.runAs(schoolA.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT uuid FROM staff WHERE user_id = ?", UUID.class, userId))).toString();
    }

    private MockHttpServletRequestBuilder certificate(String staff, String body) {
        return post(HIRING + "/staff/" + staff + "/experience-certificate").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder statusRequest(String staff, String status, String day) {
        return patch("/api/v1/staff/" + staff + "/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"" + status + "\"" + (day == null ? "" : ",\"lastWorkingDay\":\"" + day + "\"") + "}");
    }

    private MockHttpServletResponse status(String staff, String status, String day) throws Exception {
        return send(principalA, statusRequest(staff, status, day));
    }

    private byte[] pdf(String letter) throws Exception {
        MockHttpServletResponse reply = send(principalA, get(HIRING + "/letters/" + letter + "/pdf"));
        assertThat(reply.getStatus()).isEqualTo(200);
        return reply.getContentAsByteArray();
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
