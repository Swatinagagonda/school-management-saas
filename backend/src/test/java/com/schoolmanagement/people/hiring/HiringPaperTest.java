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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

/**
 * Uploaded question papers (owner, 2026-12-17, V90): PDF, .docx, JPG or PNG only, up to 10 MB, checked from the
 * bytes; per post (capitals ignored); always a download; removed with its file; the edit conflict; at most 50 a post;
 * the school wall; only hiring:manage.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff hiring: uploaded question papers")
class HiringPaperTest {

    private static final String PAPERS = "/api/v1/hiring/question-papers";
    private static final byte[] PDF = "%PDF-1.4\n%%EOF".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 1};

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;
    @Autowired private FileStorage storage;

    private PortalFixture fixture;
    private SchoolRef schoolA;
    private SchoolRef schoolB;
    private Long principalA;
    private Long principalB;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        schoolA = fixture.school("Papers A");
        schoolB = fixture.school("Papers B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("PDF, .docx, JPG and PNG are taken; anything else, or over 10 MB, is refused; listed per post, capitals ignored")
    void typesAndList() throws Exception {
        JsonNode pdf = upload(principalA, "Mathematics teacher", "Written test, Set A", "../set a.pdf", PDF, 201);
        assertThat(pdf.get("fileName").asText()).isEqualTo("set a.pdf");
        assertThat(pdf.get("contentType").asText()).isEqualTo("application/pdf");
        upload(principalA, "mathematics TEACHER", "Set B (scan)", "scan.jpg", JPEG, 201);
        upload(principalA, "Mathematics teacher", "Set C (photo)", "photo.png", PNG, 201);
        upload(principalA, "Mathematics teacher", "Set D", "set d.docx", docx(), 201);

        JsonNode list = body(principalA, get(PAPERS).param("post", "MATHEMATICS teacher"));
        assertThat(list).hasSize(4);
        assertThat(list.get(0).get("post").asText()).as("the post's first spelling").isEqualTo("Mathematics teacher");

        assertThat(send(principalA, paper("Clerk", "Old", "old.doc", ole())).getStatus()).isEqualTo(422);
        assertThat(send(principalA, paper("Clerk", "Text", "notes.pdf", "text".getBytes(StandardCharsets.UTF_8))).getStatus()).isEqualTo(422);
        assertThat(send(principalA, paper("Clerk", "WebP", "x.png", webp())).getStatus()).as("no WebP").isEqualTo(422);
        MockHttpServletResponse big = send(principalA, paper("Clerk", "Big", "big.pdf", Arrays.copyOf(PDF, HiringPaperService.MAX_BYTES + 1)));
        assertThat(big.getStatus()).isEqualTo(422);
        assertThat(big.getContentAsString()).contains("10 MB");
        assertThat(send(principalA, paper("Clerk", " ", "a.pdf", PDF)).getStatus()).as("a title is needed").isEqualTo(422);
    }

    @Test
    @DisplayName("always a download, not cached; removed with its file; the edit conflict")
    void downloadAndRemove() throws Exception {
        JsonNode p = upload(principalA, "Clerk", "Written test", "test.pdf", PDF, 201);
        String id = p.get("id").asText();
        MockHttpServletResponse file = send(principalA, get(PAPERS + "/" + id + "/file"));
        assertThat(file.getStatus()).isEqualTo(200);
        assertThat(file.getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");
        assertThat(file.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        assertThat(file.getContentAsByteArray()).isEqualTo(PDF);

        String key = fileKey(id);
        assertThat(storage.read(schoolA.id(), key)).isPresent();
        assertThat(send(principalA, delete(PAPERS + "/" + id).param("version", "99")).getStatus()).isEqualTo(409);
        assertThat(send(principalA, delete(PAPERS + "/" + id).param("version", p.get("version").asText())).getStatus()).isEqualTo(204);
        assertThat(storage.read(schoolA.id(), key)).as("the file goes too").isEmpty();
        assertThat(body(principalA, get(PAPERS).param("post", "Clerk"))).isEmpty();
    }

    @Test
    @DisplayName("at most 50 papers a post")
    void atMost50() throws Exception {
        fixture.run(schoolA, () -> jdbc.update("""
                INSERT INTO hiring_question_papers (uuid, school_id, post, title, file_key, file_name, file_type, file_size, created_at, updated_at)
                SELECT gen_random_uuid(), ?, 'Clerk', 'Paper ' || n, 'schools/0/x/' || n, 'p.pdf', 'application/pdf', 10, NOW(), NOW()
                  FROM generate_series(1, 50) n""", schoolA.id()));
        MockHttpServletResponse full = send(principalA, paper("Clerk", "One more", "a.pdf", PDF));
        assertThat(full.getStatus()).isEqualTo(422);
        assertThat(full.getContentAsString()).contains("50 question papers");
        upload(principalA, "Librarian", "One more", "a.pdf", PDF, 201);
    }

    @Test
    @DisplayName("the school wall: school B can't list, download or remove school A's papers; only hiring:manage")
    void wallAndSwitch() throws Exception {
        JsonNode p = upload(principalA, "Clerk", "Written test", "test.pdf", PDF, 201);
        String id = p.get("id").asText();
        assertThat(body(principalB, get(PAPERS).param("post", "Clerk"))).isEmpty();
        assertThat(send(principalB, get(PAPERS + "/" + id + "/file")).getStatus()).isEqualTo(404);
        assertThat(send(principalB, delete(PAPERS + "/" + id).param("version", p.get("version").asText())).getStatus()).isEqualTo(404);
        Long seenByB = TenantContext.runAs(schoolB.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM hiring_question_papers", Long.class)));
        assertThat(seenByB).isZero();
        assertThat(storage.read(schoolB.id(), fileKey(id))).isEmpty();

        Long adminA = ready(fixture.adminId(schoolA));
        Long teacherA = ready(fixture.teacher(schoolA, "Tara"));
        assertThat(send(adminA, get(PAPERS).param("post", "Clerk")).getStatus()).isEqualTo(403);
        assertThat(send(teacherA, get(PAPERS + "/" + id + "/file")).getStatus()).isEqualTo(403);
    }

    // =====================================================================

    private AbstractMockHttpServletRequestBuilder<?> paper(String post, String title, String name, byte[] bytes) {
        return multipart(PAPERS).file(new MockMultipartFile("file", name, "application/octet-stream", bytes))
                .param("post", post).param("title", title);
    }

    private JsonNode upload(Long user, String post, String title, String name, byte[] bytes, int status) throws Exception {
        MockHttpServletResponse reply = send(user, paper(post, title, name, bytes));
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(status);
        return json.readTree(reply.getContentAsString());
    }

    private String fileKey(String id) {
        return TenantContext.runAs(schoolA.id(), () -> tx.execute(s -> jdbc.queryForObject(
                "SELECT file_key FROM hiring_question_papers WHERE uuid = ?", String.class, UUID.fromString(id))));
    }

    private static byte[] docx() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write("<w:document/>".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    private static byte[] ole() {
        byte[] b = new byte[64];
        System.arraycopy(new byte[] {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1}, 0, b, 0, 8);
        return b;
    }

    private static byte[] webp() {
        return "RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.US_ASCII);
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
