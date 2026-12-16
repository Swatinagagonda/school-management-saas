package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.storage.FileStorage;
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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Staff hiring, V88 (owner, 2026-12-16): the DPDP notice and the candidate's recorded agreement, the optional details,
 * and the resume: PDF or Word only, 5 MB, checked from its bytes, its file removed when replaced, removed, or the
 * candidate is deleted by hand or under the 12-month rule; the school wall.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff hiring: resume and DPDP consent")
class HiringResumeConsentTest {

    private static final String HIRING = "/api/v1/hiring";
    private static final byte[] PDF = "%PDF-1.4\n1 0 obj << >> endobj\ntrailer << >>\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;
    @Autowired private FileStorage storage;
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
        schoolA = fixture.school("Resume A");
        schoolB = fixture.school("Resume B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("the notice names the school, what is kept and why, for how long, the rights and the Board; no Aadhaar")
    void notice() throws Exception {
        JsonNode notice = body(principalA, get(HIRING + "/notice"));
        assertThat(notice.get("version").asText()).isEqualTo(HiringNotice.VERSION);
        assertThat(notice.get("title").asText()).contains("Resume A");
        String points = notice.get("points").toString();
        assertThat(points).contains("What we collect", "Why", "Who sees it", "12 months", "see, correct or delete",
                "If nothing happens on your application for 12 months", "Future openings (only if you agree)",
                "withdraw your agreement", "Data Protection Board of India", "never ask for Aadhaar");
        assertThat(notice.get("agreement").asText()).contains("18 or older");
    }

    @Test
    @DisplayName("a new candidate needs a recorded agreement; it is kept with the notice's version and never changed")
    void consent() throws Exception {
        MockHttpServletResponse none = send(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Meena", null)));
        assertThat(none.getStatus()).isEqualTo(422);
        assertThat(none.getContentAsString()).contains("DPDP");
        MockHttpServletResponse pretend = send(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Meena", "APPLY_LINK")));
        assertThat(pretend.getStatus()).isEqualTo(422);

        JsonNode added = body(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Meena", "ON_PAPER")), 201).get("candidate");
        assertThat(added.get("consentHow").asText()).isEqualTo("ON_PAPER");
        assertThat(added.get("consentNotice").asText()).isEqualTo(HiringNotice.VERSION);
        assertThat(added.get("consentAt").isNull()).isFalse();
        assertThat(added.get("source").asText()).isEqualTo("OFFICE");
        assertThat(added.get("qualification").asText()).isEqualTo("M.Sc., B.Ed.");
        assertThat(added.get("experienceYears").asInt()).isEqualTo(4);

        String id = added.get("id").asText();
        JsonNode changed = body(principalA, put(HIRING + "/candidates/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Meenakshi", "BY_EMAIL").replace("}", ",\"version\":" + added.get("version").asLong() + "}")))
                .get("candidate");
        assertThat(changed.get("firstName").asText()).isEqualTo("Meenakshi");
        assertThat(changed.get("consentHow").asText()).as("the agreement is never changed").isEqualTo("ON_PAPER");
        assertThat(changed.get("consentAt").asText()).isEqualTo(added.get("consentAt").asText());

        MockHttpServletResponse tooLong = send(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Ravi", "IN_PERSON").replace("\"experienceYears\":4", "\"experienceYears\":61")));
        assertThat(tooLong.getStatus()).isEqualTo(400);
    }

    @Test
    @DisplayName("a resume: PDF or .docx only (never .doc), always a download with a cleaned name; else, or over 5 MB, refused")
    void resumeTypes() throws Exception {
        String id = add("Meena");
        JsonNode withPdf = upload(id, "../../Meena <Rao> CV.pdf", PDF, 200).get("candidate");
        assertThat(withPdf.get("resume").get("fileName").asText()).as("folders and odd characters gone").isEqualTo("Meena Rao CV.pdf");
        assertThat(withPdf.get("resume").get("contentType").asText()).isEqualTo("application/pdf");
        MockHttpServletResponse open = send(principalA, get(HIRING + "/candidates/" + id + "/resume"));
        assertThat(open.getStatus()).isEqualTo(200);
        assertThat(open.getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");
        assertThat(open.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(open.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        assertThat(open.getContentAsByteArray()).isEqualTo(PDF);
        assertThat(upload(id, "ರಾವ್ resume.exe", PDF, 200).get("candidate").get("resume").get("fileName").asText())
                .as("the ending follows the content; Kannada kept").isEqualTo("ರಾವ್ resume.pdf");

        upload(id, "cv.docx", docx(), 200);
        MockHttpServletResponse word = send(principalA, get(HIRING + "/candidates/" + id + "/resume"));
        assertThat(word.getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");
        assertThat(word.getContentType()).contains("wordprocessingml");

        byte[] doc = new byte[64];
        System.arraycopy(new byte[] {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1}, 0, doc, 0, 8);
        assertThat(sendUpload(id, "old.doc", doc).getStatus()).as("the old .doc is refused").isEqualTo(422);

        MockHttpServletResponse text = sendUpload(id, "cv.pdf", "just text, named .pdf".getBytes(StandardCharsets.UTF_8));
        assertThat(text.getStatus()).isEqualTo(422);
        assertThat(text.getContentAsString()).contains("PDF or a Word file");
        byte[] big = Arrays.copyOf(PDF, HiringResumeService.MAX_BYTES + 1);
        MockHttpServletResponse tooBig = sendUpload(id, "big.pdf", big);
        assertThat(tooBig.getStatus()).isEqualTo(422);
        assertThat(tooBig.getContentAsString()).contains("5 MB");
    }

    @Test
    @DisplayName("the old file goes when the resume is replaced or removed, and when the candidate is deleted")
    void filesRemoved() throws Exception {
        String id = add("Meena");
        upload(id, "first.pdf", PDF, 200);
        String first = key(id);
        upload(id, "second.pdf", PDF, 200);
        String second = key(id);
        assertThat(second).isNotEqualTo(first);
        assertThat(storage.read(schoolA.id(), first)).as("the replaced file is gone").isEmpty();
        assertThat(storage.read(schoolA.id(), second)).isPresent();

        body(principalA, delete(HIRING + "/candidates/" + id + "/resume"));
        JsonNode after = body(principalA, get(HIRING + "/candidates/" + id)).get("candidate");
        assertThat(after.get("resume") == null || after.get("resume").isNull()).isTrue();
        assertThat(storage.read(schoolA.id(), second)).as("the removed file is gone").isEmpty();

        upload(id, "third.pdf", PDF, 200);
        String third = key(id);
        assertThat(send(principalA, delete(HIRING + "/candidates/" + id)).getStatus()).isBetween(200, 204);
        assertThat(storage.read(schoolA.id(), third)).as("deleted with the candidate").isEmpty();
    }

    @Test
    @DisplayName("keep on file: optional when adding, can be withdrawn by unticking, with when it was given")
    void keepOnFile() throws Exception {
        JsonNode kept = body(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Meena", "IN_PERSON").replace("}", ",\"keepOnFile\":true}")), 201).get("candidate");
        assertThat(kept.get("keepOnFile").asBoolean()).isTrue();
        assertThat(kept.get("keepOnFileAt").isNull()).isFalse();
        JsonNode withdrawn = body(principalA, put(HIRING + "/candidates/" + kept.get("id").asText()).contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Meena", null).replace("}", ",\"keepOnFile\":false,\"version\":" + kept.get("version").asLong() + "}")))
                .get("candidate");
        assertThat(withdrawn.get("keepOnFile").asBoolean()).isFalse();
        assertThat(withdrawn.get("keepOnFileAt") == null || withdrawn.get("keepOnFileAt").isNull()).isTrue();
        JsonNode plain = body(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Ravi", "IN_PERSON")), 201).get("candidate");
        assertThat(plain.get("keepOnFile").asBoolean()).as("off unless agreed").isFalse();
    }

    @Test
    @DisplayName("inactive open applications go after 12 months, with a 30-day warning; kept-on-file, Selected and later never; dry run")
    void inactiveApplications() throws Exception {
        String applied = add("Asha");
        upload(applied, "cv.pdf", PDF, 200);
        String asha = key(applied);
        String interview = add("Indu");
        String kept = body(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate("Kiran", "IN_PERSON").replace("}", ",\"keepOnFile\":true}")), 201).get("candidate").get("id").asText();
        String selected = add("Sunil");
        String recentRound = add("Rita");
        body(principalA, post(HIRING + "/candidates/" + recentRound + "/rounds").contentType(MediaType.APPLICATION_JSON)
                .content("{\"roundName\":\"Demo class\",\"interviewer\":\"Principal\",\"heldOn\":\"2026-12-02\",\"result\":\"ON_HOLD\"}"), 201);
        String soon = add("Sona");
        String fresh = add("Fatima");

        fixture.run(schoolA, () -> {
            jdbc.update("UPDATE hiring_candidates SET stage = 'INTERVIEW' WHERE uuid = ?", UUID.fromString(interview));
            jdbc.update("UPDATE hiring_candidates SET stage = 'SELECTED' WHERE uuid = ?", UUID.fromString(selected));
            for (String id : new String[] {applied, interview, kept, selected, recentRound}) {
                jdbc.update("UPDATE hiring_candidates SET updated_at = NOW() - INTERVAL '13 months' WHERE uuid = ?", UUID.fromString(id));
            }
            // Twelve months less a fortnight: removed within the next 30 days, not yet.
            jdbc.update("UPDATE hiring_candidates SET updated_at = NOW() - INTERVAL '12 months' + INTERVAL '14 days' WHERE uuid = ?",
                    UUID.fromString(soon));
        });

        assertThat(body(principalA, get(HIRING + "/candidates/counts")).get("removingSoon").asInt())
                .as("Asha, Indu and Sona within 30 days").isEqualTo(3);
        assertThat(retention.runInactiveFor(schoolA.id(), true)).as("dry run").isEqualTo(2);
        assertThat(body(principalA, get(HIRING + "/candidates")).get("totalElements").asInt()).as("nothing removed by a dry run").isEqualTo(7);

        assertThat(retention.runInactiveFor(schoolA.id(), false)).isEqualTo(2);
        assertThat(send(principalA, get(HIRING + "/candidates/" + applied)).getStatus()).isEqualTo(404);
        assertThat(send(principalA, get(HIRING + "/candidates/" + interview)).getStatus()).isEqualTo(404);
        assertThat(storage.read(schoolA.id(), asha)).as("the resume goes too").isEmpty();
        for (String stays : new String[] {kept, selected, recentRound, soon, fresh}) {
            assertThat(send(principalA, get(HIRING + "/candidates/" + stays)).getStatus()).isEqualTo(200);
        }
        assertThat(retention.runInactiveFor(schoolA.id(), false)).as("nothing more").isZero();
        assertThat(retention.runInactiveFor(schoolB.id(), false)).as("another school's run is its own").isZero();
    }

    @Test
    @DisplayName("the 12-month rule removes a rejected candidate's resume file too")
    void retentionRemovesFile() throws Exception {
        String id = add("Meena");
        upload(id, "cv.pdf", PDF, 200);
        String file = key(id);
        LocalDate longAgo = LocalDate.now().minusMonths(13);
        fixture.run(schoolA, () -> jdbc.update(
                "UPDATE hiring_candidates SET stage = 'REJECTED', stage_on = ?, applied_on = ? WHERE uuid = ?",
                longAgo, longAgo, UUID.fromString(id)));
        assertThat(retention.runFor(schoolA.id(), false)).isEqualTo(1);
        assertThat(storage.read(schoolA.id(), file)).isEmpty();
    }

    @Test
    @DisplayName("the school wall: school B can't open, replace or remove school A's resume")
    void schoolWall() throws Exception {
        String id = add("Meena");
        upload(id, "cv.pdf", PDF, 200);
        assertThat(send(principalB, get(HIRING + "/candidates/" + id + "/resume")).getStatus()).isEqualTo(404);
        assertThat(send(principalB, multipart(HttpMethod.PUT, HIRING + "/candidates/" + id + "/resume")
                .file(new MockMultipartFile("file", "x.pdf", "application/pdf", PDF))).getStatus()).isEqualTo(404);
        assertThat(send(principalB, delete(HIRING + "/candidates/" + id + "/resume")).getStatus()).isEqualTo(404);
        assertThat(storage.read(schoolB.id(), key(id))).as("not under school B's key").isEmpty();
        assertThat(send(principalA, get(HIRING + "/candidates/" + id + "/resume")).getStatus()).isEqualTo(200);
    }

    // =====================================================================

    private String candidate(String first, String consentHow) {
        return "{\"firstName\":\"" + first + "\",\"lastName\":\"Rao\",\"phone\":\"+919845000111\",\"appliedFor\":\"Clerk\","
                + "\"staffType\":\"NON_TEACHING\",\"appliedOn\":\"2026-12-01\",\"qualification\":\"M.Sc., B.Ed.\","
                + "\"experienceYears\":4" + (consentHow == null ? "" : ",\"consentHow\":\"" + consentHow + "\"") + "}";
    }

    private String add(String first) throws Exception {
        return body(principalA, post(HIRING + "/candidates").contentType(MediaType.APPLICATION_JSON)
                .content(candidate(first, "IN_PERSON")), 201).get("candidate").get("id").asText();
    }

    private JsonNode upload(String id, String name, byte[] bytes, int status) throws Exception {
        MockHttpServletResponse reply = sendUpload(id, name, bytes);
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(status);
        return json.readTree(reply.getContentAsString());
    }

    private MockHttpServletResponse sendUpload(String id, String name, byte[] bytes) throws Exception {
        return send(principalA, multipart(HttpMethod.PUT, HIRING + "/candidates/" + id + "/resume")
                .file(new MockMultipartFile("file", name, "application/octet-stream", bytes)));
    }

    private String key(String id) {
        return TenantContext.runAs(schoolA.id(), () -> tx.execute(s -> jdbc.queryForObject(
                "SELECT resume_key FROM hiring_candidates WHERE uuid = ?", String.class, UUID.fromString(id))));
    }

    private static byte[] docx() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Types/>".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write("<w:document/>".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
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

    private MockHttpServletResponse send(Long userId, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }
}
