package com.schoolmanagement.people.certificate;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Student certificates, step C1 (owner, 2026-12-13, V81): issued only when the office confirms, each with its own
 * serial, date and issuer; searchable; cancelled with a reason, never deleted; behind the school wall; for admins only
 * once the principal turns "Certificates" on.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Student certificates: issue, history, cancel")
class CertificateTest {

    private static final String CERTS = "/api/v1/certificates";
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
    private Long adminA;
    private StudentRef asha;
    private StudentRef ravi;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        schoolA = fixture.school("Certificates A");
        schoolB = fixture.school("Certificates B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        adminA = ready(fixture.adminId(schoolA));
        asha = fixture.enrolled(schoolA, "Asha", schoolA.sectionA());
        ravi = fixture.enrolled(schoolA, "Ravi", schoolA.sectionB());
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("issued as confirmed: one serial each, in order, with the date, the issuer and the class as printed")
    void issue() throws Exception {
        present(asha, "2026-06-01", "2026-06-02");
        MockHttpServletResponse reply = issue(principalA, award(asha, "ATTENDANCE_100", null, "2026-06-01", "2026-06-30"),
                award(ravi, "GOOD_CITIZENSHIP", null, null, null));
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(201);
        JsonNode issued = json.readTree(reply.getContentAsString());
        assertThat(issued.get(0).get("serial").asText()).isEqualTo("CERT-" + YEAR + "-0001");
        assertThat(issued.get(1).get("serial").asText()).isEqualTo("CERT-" + YEAR + "-0002");
        assertThat(issued.get(0).get("title").asText()).isEqualTo("100% Attendance");
        assertThat(issued.get(0).get("className").asText()).isEqualTo("Grade 5 – A");
        assertThat(issued.get(1).get("className").asText()).isEqualTo("Grade 5 – B");
        assertThat(issued.get(0).get("issuedOn").asText()).isNotBlank();
        assertThat(issued.get(0).get("issuedBy").asText()).isNotBlank().isNotEqualTo("Unknown");
        // Another school counts from its own first.
        StudentRef meera = fixture.enrolled(schoolB, "Meera", schoolB.sectionA());
        JsonNode theirs = json.readTree(issue(principalB, award(meera, "MOST_IMPROVED", null, null, null)).getContentAsString());
        assertThat(theirs.get(0).get("serial").asText()).isEqualTo("CERT-" + YEAR + "-0001");
    }

    @Test
    @DisplayName("checked first, all or none: no period for attendance, an unnamed custom award, a duplicate; nothing issued")
    void allOrNone() throws Exception {
        assertThat(issue(principalA, award(asha, "ATTENDANCE_100", null, null, null)).getStatus()).isEqualTo(422);
        assertThat(issue(principalA, award(asha, "CUSTOM", "  ", null, null)).getStatus()).isEqualTo(422);
        assertThat(issue(principalA, award(asha, "MOST_IMPROVED", null, "2026-06-10", "2026-06-01")).getStatus()).isEqualTo(422);
        // The first is fine, the second is not: neither is issued.
        assertThat(issue(principalA, award(asha, "STUDENT_OF_CLASS", null, null, null),
                award(ravi, "CUSTOM", null, null, null)).getStatus()).isEqualTo(422);
        assertThat(history(principalA, "").get("totalElements").asInt()).isZero();

        assertThat(issue(principalA, award(asha, "CUSTOM", "Best in Science Fair", null, null)).getStatus()).isEqualTo(201);
        MockHttpServletResponse again = issue(principalA, award(asha, "CUSTOM", "best in science fair", null, null));
        assertThat(again.getStatus()).isEqualTo(422);
        assertThat(again.getContentAsString()).contains("already has");
    }

    @Test
    @DisplayName("the history: newest first, by name, serial or title, and award; cancelled with a reason, kept, serial never reused")
    void historyAndCancel() throws Exception {
        issue(principalA, award(asha, "ACADEMIC_EXCELLENCE", null, null, null));
        issue(principalA, award(ravi, "GOOD_CITIZENSHIP", null, null, null));
        assertThat(history(principalA, "").get("totalElements").asInt()).isEqualTo(2);
        assertThat(history(principalA, "?q=asha").get("content").get(0).get("title").asText()).isEqualTo("Academic Excellence");
        assertThat(history(principalA, "?q=CERT-" + YEAR + "-0002").get("content").get(0).get("studentName").asText()).contains("Ravi");
        assertThat(history(principalA, "?kind=GOOD_CITIZENSHIP").get("totalElements").asInt()).isEqualTo(1);

        String id = history(principalA, "?q=asha").get("content").get(0).get("id").asText();
        assertThat(send(principalA, post(CERTS + "/" + id + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"\"}")).getStatus()).isEqualTo(422);
        JsonNode cancelled = json.readTree(body(principalA, post(CERTS + "/" + id + "/cancel")
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Printed with the wrong name\"}")));
        assertThat(cancelled.get("cancelled").asBoolean()).isTrue();
        assertThat(cancelled.get("cancelReason").asText()).isEqualTo("Printed with the wrong name");
        assertThat(history(principalA, "").get("totalElements").asInt()).isEqualTo(1);
        assertThat(history(principalA, "?withCancelled=true").get("totalElements").asInt()).isEqualTo(2);

        // Once cancelled, the same award can be issued again, with a new serial.
        JsonNode reissued = json.readTree(issue(principalA, award(asha, "ACADEMIC_EXCELLENCE", null, null, null)).getContentAsString());
        assertThat(reissued.get(0).get("serial").asText()).isEqualTo("CERT-" + YEAR + "-0003");
    }

    @Test
    @DisplayName("the school wall: school B neither sees nor cancels school A's certificates, nor issues to A's students")
    void schoolWall() throws Exception {
        issue(principalA, award(asha, "STUDENT_OF_CLASS", null, null, null));
        String id = history(principalA, "").get("content").get(0).get("id").asText();
        assertThat(history(principalB, "").get("totalElements").asInt()).isZero();
        assertThat(send(principalB, get(CERTS + "/" + id)).getStatus()).isEqualTo(404);
        assertThat(send(principalB, post(CERTS + "/" + id + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Not ours\"}")).getStatus()).isEqualTo(404);
        assertThat(issue(principalB, award(asha, "MOST_IMPROVED", null, null, null)).getStatus()).isEqualTo(404);
        Long seen = TenantContext.runAs(schoolB.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM student_certificates", Long.class)));
        assertThat(seen).isZero();
    }

    @Test
    @DisplayName("an admin: off, even for a school's first admin, until the principal turns Certificates on")
    void adminSwitch() throws Exception {
        assertThat(send(adminA, get(CERTS)).getStatus()).isEqualTo(403);
        assertThat(issue(adminA, award(asha, "MOST_IMPROVED", null, null, null)).getStatus()).isEqualTo(403);
        assertThat(AdminFeature.everything()).doesNotContain(AdminFeature.CERTIFICATES);

        UUID adminUuid = tx.execute(s -> userRepository.findById(adminA).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.add(AdminFeature.CERTIFICATES);
        TenantContext.runAs(schoolA.id(), () -> access.change(adminUuid, on, null));
        TenantContext.clear();
        assertThat(send(adminA, get(CERTS)).getStatus()).isEqualTo(200);
        assertThat(issue(adminA, award(asha, "MOST_IMPROVED", null, null, null)).getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("the campus limit: a branch admin neither sees nor issues for another campus's student, and issues for their own")
    void campusLimit() throws Exception {
        UUID north = campus("North");
        UUID south = campus("South");
        fixture.run(schoolA, () -> {
            jdbc.update("UPDATE students SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE id = ?", north, asha.id());
            jdbc.update("UPDATE students SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE id = ?", south, ravi.id());
        });
        // The principal sees the whole school and issues to a South student.
        assertThat(issue(principalA, award(ravi, "GOOD_CITIZENSHIP", null, null, null)).getStatus()).isEqualTo(201);
        String southCert = history(principalA, "").get("content").get(0).get("id").asText();

        Long branch = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        UUID branchUuid = tx.execute(s -> userRepository.findById(branch).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.removeAll(AdminFeature.WHOLE_SCHOOL);
        on.add(AdminFeature.CERTIFICATES);
        TenantContext.runAs(schoolA.id(), () -> access.change(branchUuid, on, north));
        TenantContext.clear();

        assertThat(history(branch, "").get("totalElements").asInt()).as("South's certificate is not listed").isZero();
        assertThat(send(branch, get(CERTS + "/" + southCert)).getStatus()).isEqualTo(404);
        assertThat(send(branch, post(CERTS + "/" + southCert + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Not my campus\"}")).getStatus()).isEqualTo(404);
        assertThat(issue(branch, award(ravi, "MOST_IMPROVED", null, null, null)).getStatus()).isEqualTo(404);
        assertThat(issue(branch, award(asha, "MOST_IMPROVED", null, null, null)).getStatus()).isEqualTo(201);
        assertThat(history(branch, "").get("totalElements").asInt()).isEqualTo(1);
        // South's certificate is untouched.
        assertThat(history(principalA, "?q=ravi").get("content").get(0).get("cancelled").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("at the same moment: serials stay unique, in order and without gaps; the same award is issued once only")
    void sameMoment() throws Exception {
        String[] kinds = {"STUDENT_OF_CLASS", "ACADEMIC_EXCELLENCE", "MOST_IMPROVED", "GOOD_CITIZENSHIP"};
        String[] forAsha = java.util.Arrays.stream(kinds).map(k -> award(asha, k, null, null, null)).toArray(String[]::new);
        String[] forRavi = java.util.Arrays.stream(kinds).map(k -> award(ravi, k, null, null, null)).toArray(String[]::new);
        String race = award(asha, "CUSTOM", "Science Fair Winner", null, null);
        java.util.List<java.util.concurrent.Callable<MockHttpServletResponse>> jobs = java.util.List.of(
                () -> issue(principalA, forAsha), () -> issue(principalA, forRavi),
                () -> issue(principalA, race), () -> issue(principalA, race));
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(jobs.size());
        java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<MockHttpServletResponse>> done = new java.util.ArrayList<>();
        for (var job : jobs) {
            done.add(pool.submit(() -> { go.await(); return job.call(); }));
        }
        go.countDown();
        java.util.List<MockHttpServletResponse> replies = new java.util.ArrayList<>();
        for (var f : done) {
            replies.add(f.get(60, java.util.concurrent.TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(replies.get(0).getStatus()).as(replies.get(0).getContentAsString()).isEqualTo(201);
        assertThat(replies.get(1).getStatus()).as(replies.get(1).getContentAsString()).isEqualTo(201);
        // The race: exactly one of the two issued it; the other was told it already exists.
        java.util.List<Integer> raced = java.util.List.of(replies.get(2).getStatus(), replies.get(3).getStatus());
        assertThat(raced).containsExactlyInAnyOrder(201, 422);

        // Each confirmation's serials are in order; all of them together run 0001 to 0009 with no gap and no repeat.
        for (int i = 0; i < 2; i++) {
            JsonNode issued = json.readTree(replies.get(i).getContentAsString());
            for (int j = 1; j < issued.size(); j++) {
                assertThat(issued.get(j).get("serial").asText()).isGreaterThan(issued.get(j - 1).get("serial").asText());
            }
        }
        java.util.List<String> serials = new java.util.ArrayList<>();
        history(principalA, "?size=100").get("content").forEach(c -> serials.add(c.get("serial").asText()));
        java.util.List<String> expected = java.util.stream.IntStream.rangeClosed(1, 9)
                .mapToObj(n -> "CERT-%s-%04d".formatted(YEAR, n)).toList();
        assertThat(serials).containsExactlyInAnyOrderElementsOf(expected);
        assertThat(history(principalA, "?q=science fair").get("totalElements").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("printed as issued: letterhead words, the student, the award, the serial and date; several in one file; cancelled never")
    void pdf() throws Exception {
        present(asha, "2026-06-01", "2026-06-02");
        JsonNode issued = json.readTree(issue(principalA, award(asha, "ATTENDANCE_100", null, "2026-06-01", "2026-06-30"),
                award(ravi, "CUSTOM", "Best Science Project", null, null)).getContentAsString());
        String first = issued.get(0).get("id").asText();
        String second = issued.get(1).get("id").asText();

        MockHttpServletResponse one = send(principalA, get(CERTS + "/" + first + "/pdf"));
        assertThat(one.getStatus()).isEqualTo(200);
        assertThat(one.getContentType()).isEqualTo("application/pdf");
        assertThat(one.getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("Certificate-CERT-" + YEAR + "-0001.pdf");
        String text = pdfText(one.getContentAsByteArray());
        assertThat(text).contains("This is to certify that", "Asha", "Grade 5 – A", "100% Attendance",
                "01-06-2026 to 30-06-2026", "CERT-" + YEAR + "-0001", "Principal");

        MockHttpServletResponse both = send(principalA, get(CERTS + "/pdf?ids=" + first + "," + second));
        assertThat(both.getStatus()).isEqualTo(200);
        try (org.apache.pdfbox.pdmodel.PDDocument d = org.apache.pdfbox.Loader.loadPDF(both.getContentAsByteArray())) {
            assertThat(d.getNumberOfPages()).isEqualTo(2);
        }
        assertThat(pdfText(both.getContentAsByteArray())).contains("Best Science Project", "Ravi");

        // One layout for every award; the title is "Certificate of" and the award, and a reprint keeps it word for word.
        assertThat(pdfTitle(one.getContentAsByteArray())).isEqualTo("Certificate of 100% Attendance");
        assertThat(text).contains("of 100% Attendance", "for achieving 100% attendance from 01-06-2026 to 30-06-2026.")
                .contains("AWARD", "Class Teacher", "Academic year 2026-2027", "with our warm congratulations")
                .doesNotContain("Issued by");
        MockHttpServletResponse again = send(principalA, get(CERTS + "/" + first + "/pdf"));
        assertThat(pdfTitle(again.getContentAsByteArray())).isEqualTo("Certificate of 100% Attendance");
        assertThat(pdfText(again.getContentAsByteArray())).isEqualTo(text);
        assertThat(pdfTitle(send(principalA, get(CERTS + "/" + second + "/pdf")).getContentAsByteArray()))
                .isEqualTo("Certificate of Best Science Project");

        // Another school cannot print it; a cancelled one is never printed.
        assertThat(send(principalB, get(CERTS + "/" + first + "/pdf")).getStatus()).isEqualTo(404);
        body(principalA, post(CERTS + "/" + second + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Wrong project\"}"));
        MockHttpServletResponse cancelled = send(principalA, get(CERTS + "/" + second + "/pdf"));
        assertThat(cancelled.getStatus()).isEqualTo(422);
        assertThat(cancelled.getContentAsString()).contains("cancelled");
    }

    @Test
    @DisplayName("names in Kannada and Hindi print, on a page with no image at all when there is no logo or signature (no QR, no barcode)")
    void scriptsAndNoCodes() throws Exception {
        CertificatePdf.Printed kannada = new CertificatePdf.Printed("CERT-2026-0007", LocalDate.of(2026, 12, 13), "Meena Rao",
                "ಅನನ್ಯ ರಾವ್", "Grade 5 – A", CertificateKind.GOOD_CITIZENSHIP, "Good Citizenship", null, null, null, null, "2026-27");
        CertificatePdf.Printed hindi = new CertificatePdf.Printed("CERT-2026-0008", LocalDate.of(2026, 12, 13), "Meena Rao",
                "अनन्या शर्मा", "Grade 5 – B", CertificateKind.MOST_IMPROVED, "Most Improved Student", "For steady effort all term.",
                null, null, null, null);
        byte[] pdf = CertificatePdf.write(new com.schoolmanagement.common.pdf.PdfLetterhead.Head("Greenfield Public School",
                "Mysuru", null, null, null, false, null), null, java.util.List.of(kannada, hindi));
        try (org.apache.pdfbox.pdmodel.PDDocument d = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            assertThat(d.getNumberOfPages()).isEqualTo(2);
            for (org.apache.pdfbox.pdmodel.PDPage page : d.getPages()) {
                for (org.apache.pdfbox.cos.COSName name : page.getResources().getXObjectNames()) {
                    assertThat(page.getResources().getXObject(name))
                            .as("nothing drawn as a picture: no QR code, no barcode")
                            .isNotInstanceOf(org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject.class);
                }
            }
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(d);
            assertThat(text).contains("CERT-2026-0007", "CERT-2026-0008", "Good Citizenship", "For steady effort all term.");
        }
    }

    // =====================================================================

    @Test
    @DisplayName("the title: Certificate of Honour for Student of the Class; a custom name at most 40 letters, never \"Certificate of\" twice; the academic year by name")
    void titles() throws Exception {
        assertThat(CertificateKind.STUDENT_OF_CLASS.heading("Student of the Class")).isEqualTo("Certificate of Honour: Student of the Class");
        assertThat(CertificateKind.ACADEMIC_EXCELLENCE.heading("Academic Excellence")).isEqualTo("Certificate of Academic Excellence");
        assertThat(CertificateKind.MOST_IMPROVED.heading("Most Improved Student")).isEqualTo("Certificate of Most Improved Student");
        assertThat(CertificateKind.GOOD_CITIZENSHIP.heading("Good Citizenship")).isEqualTo("Certificate of Good Citizenship");

        MockHttpServletResponse tooLong = issue(principalA, award(asha, "CUSTOM", "x".repeat(41), null, null));
        assertThat(tooLong.getStatus()).isEqualTo(422);
        assertThat(tooLong.getContentAsString()).contains("40");
        String longLine = "{\"studentId\":\"" + asha.uuid() + "\",\"kind\":\"GOOD_CITIZENSHIP\",\"reason\":\"" + "y".repeat(101) + "\"}";
        assertThat(issue(principalA, longLine).getStatus()).isEqualTo(422);

        // A last year that ended, so its whole period can be given; the line then names the year.
        fixture.run(schoolA, () -> jdbc.update("""
                INSERT INTO academic_sessions (uuid, school_id, name, start_date, end_date, is_current, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, '2024-25', DATE '2024-06-01', DATE '2025-03-31', FALSE, NOW(), NOW())""",
                schoolA.id()));
        JsonNode issued = json.readTree(issue(principalA,
                award(asha, "CUSTOM", "Certificate of Science Fair", null, null),
                award(ravi, "STUDENT_OF_CLASS", null, "2024-06-01", "2025-03-31")).getContentAsString());
        assertThat(issued.get(0).get("title").asText()).isEqualTo("Science Fair");
        MockHttpServletResponse star = send(principalA, get(CERTS + "/" + issued.get(1).get("id").asText() + "/pdf"));
        assertThat(pdfTitle(star.getContentAsByteArray())).isEqualTo("Certificate of Honour: Student of the Class");
        assertThat(pdfText(star.getContentAsByteArray()))
                .contains("for being chosen Student of the Class during the academic year 2024-25.");
    }

    private String pdfTitle(byte[] pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument d = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            return d.getDocumentInformation().getTitle();
        }
    }

    private String pdfText(byte[] pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument d = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            return new org.apache.pdfbox.text.PDFTextStripper().getText(d);
        }
    }

    /** Asha on Section A's register, present on these days (100% Attendance is only issued from the register). */
    private void present(StudentRef student, String... days) {
        for (String day : days) {
            fixture.run(schoolA, () -> jdbc.update("""
                    INSERT INTO attendance_records (uuid, school_id, student_id, section_id, session_id, attendance_date,
                                                    status, marked_at, created_at, updated_at)
                    VALUES (gen_random_uuid(), ?, ?, (SELECT id FROM sections WHERE uuid = ?),
                            (SELECT id FROM academic_sessions WHERE school_id = ? AND is_current), CAST(? AS DATE),
                            'PRESENT', NOW(), NOW(), NOW())""",
                    schoolA.id(), student.id(), schoolA.sectionA().id(), schoolA.id(), day));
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

    private String award(StudentRef student, String kind, String title, String from, String to) {
        return "{\"studentId\":\"" + student.uuid() + "\",\"kind\":\"" + kind + "\""
                + (title == null ? "" : ",\"title\":\"" + title + "\"")
                + (from == null ? "" : ",\"periodFrom\":\"" + from + "\",\"periodTo\":\"" + to + "\"") + "}";
    }

    private MockHttpServletResponse issue(Long user, String... awards) throws Exception {
        return send(user, post(CERTS).contentType(MediaType.APPLICATION_JSON)
                .content("{\"awards\":[" + String.join(",", awards) + "]}"));
    }

    private JsonNode history(Long user, String query) throws Exception {
        MockHttpServletResponse reply = send(user, get(CERTS + query));
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(200);
        return json.readTree(reply.getContentAsString());
    }

    private Long ready(Long userId) {
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", userId);
        return userId;
    }

    private String body(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse reply = send(userId, request);
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isBetween(200, 299);
        return reply.getContentAsString();
    }

    private MockHttpServletResponse send(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }
}
