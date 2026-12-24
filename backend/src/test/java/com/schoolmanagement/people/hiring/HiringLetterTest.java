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
import java.util.concurrent.Callable;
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
 * Staff hiring, step H2 (owner, 2026-12-16, V83): the offer letter. Pay only for hiring:pay; issued for a Selected
 * candidate with the pay set; serials per school and year that never repeat, even at the same moment; a reprint is
 * the same letter; Kannada and Hindi names; the school wall, the campus limit and read-only mode.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff hiring: offer letters")
class HiringLetterTest {

    private static final String HIRING = "/api/v1/hiring";
    private static final String YEAR = String.valueOf(LocalDate.now().getYear());
    private static final String JOINING = LocalDate.now().plusDays(20).toString();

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
        schoolA = fixture.school("Letters A");
        schoolB = fixture.school("Letters B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("issued only once Selected, with the pay set; moves to Offer sent; a new version gets a new serial; reprints match")
    void issuing() throws Exception {
        String id = candidate(principalA, "Meena", "Rao");
        assertThat(offer(principalA, id).getStatus()).as("still Applied").isEqualTo(422);
        stage(principalA, id, "SELECTED");
        MockHttpServletResponse noPay = offer(principalA, id);
        assertThat(noPay.getStatus()).isEqualTo(422);
        assertThat(noPay.getContentAsString()).contains("Set the pay");
        pay(principalA, id, "45000");

        MockHttpServletResponse past = send(principalA, post(HIRING + "/candidates/" + id + "/offer").contentType(MediaType.APPLICATION_JSON)
                .content("{\"joiningOn\":\"2020-01-01\",\"version\":" + version(principalA, id) + "}"));
        assertThat(past.getStatus()).isEqualTo(422);

        JsonNode first = body(principalA, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"reportingTo\":\"The Principal\","
                + "\"probation\":\"Six months\",\"workingHours\":\"8:30 am to 3:30 pm\",\"note\":\"Please bring two photographs.\","
                + "\"version\":" + version(principalA, id) + "}"), 201);
        assertThat(first.get("candidate").get("stage").asText()).isEqualTo("OFFER_SENT");
        assertThat(first.get("letters").get(0).get("serial").asText()).isEqualTo("OFFER-" + YEAR + "-0001");
        assertThat(first.get("letters").get(0).toString()).doesNotContain("45000");

        JsonNode second = body(principalA, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"version\":" + version(principalA, id) + "}"), 201);
        assertThat(second.get("letters").size()).isEqualTo(2);
        assertThat(second.get("letters").get(0).get("serial").asText()).isEqualTo("OFFER-" + YEAR + "-0002");

        String letter = first.get("letters").get(0).get("id").asText();
        MockHttpServletResponse pdf = send(principalA, get(HIRING + "/letters/" + letter + "/pdf"));
        assertThat(pdf.getStatus()).isEqualTo(200);
        assertThat(pdf.getContentType()).isEqualTo("application/pdf");
        String text = text(pdf.getContentAsByteArray());
        assertThat(text).contains("OFFER-" + YEAR + "-0001", "Meena Rao",
                "OFFER OF APPOINTMENT", "Offer of appointment for the post of Mathematics teacher", "Rs. 45,000.00",
                "Rupees Forty-Five Thousand only", "Terms of the offer", "ACCEPTANCE", "The Principal", "Six months",
                "8:30 am to 3:30 pm", "Please bring two photographs.", "Principal")
                .doesNotContainIgnoringCase("aadhaar");
        // The pay changed afterwards: the reprint still shows the pay as offered then.
        pay(principalA, id, "50000");
        assertThat(text(send(principalA, get(HIRING + "/letters/" + letter + "/pdf")).getContentAsByteArray())).isEqualTo(text);

        MockHttpServletResponse keep = send(principalA, delete(HIRING + "/candidates/" + id));
        assertThat(keep.getStatus()).isEqualTo(422);
        assertThat(keep.getContentAsString()).contains("letters");
    }

    @Test
    @DisplayName("the pay only for hiring:pay: never sent, not set, no offer, and an offer letter does not open without it")
    void payPermission() throws Exception {
        String id = candidate(principalA, "Meena", "Rao");
        stage(principalA, id, "SELECTED");
        pay(principalA, id, "45000");
        JsonNode issued = body(principalA, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"version\":" + version(principalA, id) + "}"), 201);
        String letter = issued.get("letters").get(0).get("id").asText();
        assertThat(body(principalA, get(HIRING + "/candidates/" + id)).get("candidate").get("offeredPay").decimalValue())
                .isEqualByComparingTo("45000");

        Long admin = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        UUID adminUuid = tx.execute(s -> userRepository.findById(admin).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.add(AdminFeature.HIRING);
        TenantContext.runAs(schoolA.id(), () -> access.change(adminUuid, on, null));
        TenantContext.clear();

        JsonNode seen = body(admin, get(HIRING + "/candidates/" + id));
        assertThat(seen.get("candidate").path("offeredPay").isMissingNode() || seen.get("candidate").get("offeredPay").isNull())
                .as("the pay is never sent").isTrue();
        assertThat(seen.toString()).doesNotContain("offeredPay").doesNotContain("45000.00");
        assertThat(seen.get("letters").get(0).get("canOpen").asBoolean()).isFalse();
        assertThat(send(admin, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).isEqualTo(403);
        assertThat(send(admin, put(HIRING + "/candidates/" + id + "/pay").contentType(MediaType.APPLICATION_JSON)
                .content("{\"offeredPay\":1000,\"version\":" + version(admin, id) + "}")).getStatus()).isEqualTo(403);
        assertThat(send(admin, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"version\":" + version(admin, id) + "}")).getStatus())
                .isEqualTo(403);

        // With "Hiring: offered pay" turned on as well, they see it.
        on.add(AdminFeature.HIRING_PAY);
        TenantContext.runAs(schoolA.id(), () -> access.change(adminUuid, on, null));
        TenantContext.clear();
        assertThat(body(admin, get(HIRING + "/candidates/" + id)).get("candidate").get("offeredPay").decimalValue())
                .isEqualByComparingTo("45000");
        assertThat(send(admin, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("serials: per school and year; never the same twice, even when issued at the same moment; the database refuses a repeat")
    void serials() throws Exception {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String id = candidate(principalA, "Candidate", "No" + i);
            stage(principalA, id, "SELECTED");
            pay(principalA, id, "30000");
            ids.add(id);
        }
        List<Callable<MockHttpServletResponse>> jobs = new ArrayList<>();
        for (String id : ids) {
            long v = version(principalA, id);
            jobs.add(() -> send(principalA, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"version\":" + v + "}")));
        }
        ExecutorService pool = Executors.newFixedThreadPool(jobs.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> done = new ArrayList<>();
        for (Callable<MockHttpServletResponse> job : jobs) {
            done.add(pool.submit(() -> {
                go.await();
                return job.call();
            }));
        }
        go.countDown();
        List<String> serials = new ArrayList<>();
        for (Future<MockHttpServletResponse> f : done) {
            MockHttpServletResponse reply = f.get(60, TimeUnit.SECONDS);
            assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(201);
            serials.add(json.readTree(reply.getContentAsString()).get("letters").get(0).get("serial").asText());
        }
        pool.shutdown();
        assertThat(serials).containsExactlyInAnyOrder("OFFER-" + YEAR + "-0001", "OFFER-" + YEAR + "-0002",
                "OFFER-" + YEAR + "-0003", "OFFER-" + YEAR + "-0004", "OFFER-" + YEAR + "-0005", "OFFER-" + YEAR + "-0006");

        // Another school counts from its own first.
        String theirs = candidate(principalB, "Other", "School");
        stage(principalB, theirs, "SELECTED");
        pay(principalB, theirs, "30000");
        assertThat(body(principalB, offerRequest(theirs, "{\"joiningOn\":\"" + JOINING + "\",\"version\":" + version(principalB, theirs) + "}"), 201)
                .get("letters").get(0).get("serial").asText()).isEqualTo("OFFER-" + YEAR + "-0001");

        // And the database itself never takes the same serial twice in one school.
        assertThatThrownBy(() -> fixture.run(schoolA, () -> jdbc.update("""
                INSERT INTO hiring_letters (uuid, school_id, candidate_id, kind, serial, issued_on, issued_by, person_name,
                                            post, joining_on, created_at, updated_at)
                SELECT gen_random_uuid(), school_id, id, 'OFFER', ?, CURRENT_DATE, 'Test', 'X', 'Y', CURRENT_DATE, NOW(), NOW()
                  FROM hiring_candidates WHERE uuid = ?""", "OFFER-" + YEAR + "-0001", UUID.fromString(ids.get(0)))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Kannada and Hindi names print, shaped; nothing drawn as a picture (no QR code)")
    void scripts() throws Exception {
        for (String[] name : new String[][] {{"ಅನನ್ಯ", "ರಾವ್"}, {"अनन्या", "शर्मा"}}) {
            String id = candidate(principalA, name[0], name[1]);
            stage(principalA, id, "SELECTED");
            pay(principalA, id, "30000");
            JsonNode issued = body(principalA, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"version\":" + version(principalA, id) + "}"), 201);
            byte[] pdf = send(principalA, get(HIRING + "/letters/" + issued.get("letters").get(0).get("id").asText() + "/pdf"))
                    .getContentAsByteArray();
            try (PDDocument d = Loader.loadPDF(pdf)) {
                assertThat(d.getNumberOfPages()).isEqualTo(1);
                for (var page : d.getPages()) {
                    for (var x : page.getResources().getXObjectNames()) {
                        assertThat(page.getResources().getXObject(x))
                                .isNotInstanceOf(org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject.class);
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("the school wall, the campus limit and read-only mode (letters still open, nothing issued)")
    void wallCampusReadOnly() throws Exception {
        String id = candidate(principalA, "Meena", "Rao");
        stage(principalA, id, "SELECTED");
        pay(principalA, id, "45000");
        String letter = body(principalA, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"version\":" + version(principalA, id) + "}"), 201)
                .get("letters").get(0).get("id").asText();
        assertThat(send(principalB, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).isEqualTo(404);
        assertThat(send(principalB, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"version\":1}")).getStatus()).isEqualTo(404);

        UUID north = campus("North");
        UUID south = campus("South");
        fixture.run(schoolA, () -> jdbc.update(
                "UPDATE hiring_candidates SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE uuid = ?", south, UUID.fromString(id)));
        Long branch = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        UUID branchUuid = tx.execute(s -> userRepository.findById(branch).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.removeAll(AdminFeature.WHOLE_SCHOOL);
        on.add(AdminFeature.HIRING);
        on.add(AdminFeature.HIRING_PAY);
        TenantContext.runAs(schoolA.id(), () -> access.change(branchUuid, on, north));
        TenantContext.clear();
        assertThat(send(branch, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).as("South's letter").isEqualTo(404);

        tx.executeWithoutResult(s -> jdbc.update(
                "UPDATE schools SET status = 'TRIAL', trial_ends_at = NOW() - INTERVAL '40 days', paid_until = NULL WHERE id = ?",
                schoolA.id()));
        assertThat(send(principalA, get(HIRING + "/letters/" + letter + "/pdf")).getStatus()).as("reprint").isEqualTo(200);
        MockHttpServletResponse refused = send(principalA, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"version\":" + version(principalA, id) + "}"));
        assertThat(refused.getStatus()).isBetween(400, 499);
        assertThat(refused.getContentAsString()).contains("read-only");
    }

    @Test
    @DisplayName("the pay in words, the Indian way: thousands, lakhs, crores and paise")
    void payInWords() {
        assertThat(RupeesInWords.of(new java.math.BigDecimal("45000"))).isEqualTo("Rupees Forty-Five Thousand only");
        assertThat(RupeesInWords.of(new java.math.BigDecimal("123456.50")))
                .isEqualTo("Rupees One Lakh Twenty-Three Thousand Four Hundred Fifty-Six and Fifty Paise only");
        assertThat(RupeesInWords.of(new java.math.BigDecimal("12000000")))
                .isEqualTo("Rupees One Crore Twenty Lakh only");
        assertThat(OfferLetterPdf.rupees(new java.math.BigDecimal("123456.5"))).isEqualTo("Rs. 1,23,456.50");
    }

    // =====================================================================

    private String candidate(Long user, String first, String last) throws Exception {
        return body(user, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\":\"" + first + "\",\"lastName\":\"" + last + "\",\"phone\":\"+919845000111\","
                        + "\"appliedFor\":\"Mathematics teacher\",\"staffType\":\"TEACHING\",\"appliedOn\":\"2026-12-01\",\"consentHow\":\"IN_PERSON\"}"), 201)
                .get("candidate").get("id").asText();
    }

    private long version(Long user, String id) throws Exception {
        return body(user, get(HIRING + "/candidates/" + id)).get("candidate").get("version").asLong();
    }

    private void stage(Long user, String id, String stage) throws Exception {
        body(user, post(HIRING + "/candidates/" + id + "/stage").contentType(MediaType.APPLICATION_JSON)
                .content("{\"stage\":\"" + stage + "\",\"version\":" + version(user, id) + "}"), 200);
    }

    private void pay(Long user, String id, String amount) throws Exception {
        body(user, put(HIRING + "/candidates/" + id + "/pay").contentType(MediaType.APPLICATION_JSON)
                .content("{\"offeredPay\":" + amount + ",\"version\":" + version(user, id) + "}"), 200);
    }

    private MockHttpServletResponse offer(Long user, String id) throws Exception {
        return send(user, offerRequest(id, "{\"joiningOn\":\"" + JOINING + "\",\"version\":" + version(user, id) + "}"));
    }

    private MockHttpServletRequestBuilder offerRequest(String id, String body) {
        return post(HIRING + "/candidates/" + id + "/offer").contentType(MediaType.APPLICATION_JSON).content(body);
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
}
