package com.schoolmanagement.people.idcard;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * A signature for ID cards only (owner, 2026-12-05, style editor step 6): the same checks as the card picture -- a PNG
 * or JPEG up to 2 MB, checked by what it is, re-saved without hidden data, kept with the school's own files, removable,
 * and never shown to another school. Saving the design or making a style the default keeps it.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID cards: the signature for ID cards")
class IdCardSignatureTest {

    private static final String DESIGN = "/api/v1/settings/id-card-design";

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private PortalFixture fixture;
    private SchoolRef school;
    private Long admin;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Card signature");
        admin = fixture.adminId(school);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", admin);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("a PNG is taken, re-saved as a PNG without its hidden text, and shown back; the design page hears there is one")
    void uploadAndShow() throws Exception {
        MockHttpServletResponse reply = upload(admin, "sign.png", "image/png", signatureWithHiddenText("SecretGpsSpot"));
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(200);
        assertThat(json.readTree(reply.getContentAsString()).get("cardSignatureUrl").asText())
                .startsWith("/settings/id-card-design/signature");
        MockHttpServletResponse shown = send(admin, get(DESIGN + "/signature"));
        assertThat(shown.getStatus()).isEqualTo(200);
        assertThat(shown.getContentType()).isEqualTo("image/png");
        assertThat(new String(shown.getContentAsByteArray(), StandardCharsets.ISO_8859_1)).doesNotContain("SecretGpsSpot");
        assertThat(ImageIO.read(new java.io.ByteArrayInputStream(shown.getContentAsByteArray()))).isNotNull();
    }

    @Test
    @DisplayName("a JPEG is taken too and kept as a PNG; refused before anything is kept: WebP, a text file, more than 2 MB")
    void typesAndSize() throws Exception {
        byte[] webp = new byte[64];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, webp, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, webp, 8, 4);
        assertThat(upload(admin, "sign.webp", "image/webp", webp).getStatus()).as("WebP").isEqualTo(422);
        assertThat(upload(admin, "sign.png", "image/png", "not a picture".getBytes(StandardCharsets.UTF_8))
                .getStatus()).as("text named .png").isIn(400, 422);
        byte[] big = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy(signatureWithHiddenText("x"), 0, big, 0, 8);
        assertThat(upload(admin, "big.png", "image/png", big).getStatus()).as("over 2 MB").isEqualTo(422);
        assertThat(send(admin, get(DESIGN + "/signature")).getStatus()).as("nothing kept").isEqualTo(404);

        assertThat(upload(admin, "sign.jpg", "image/jpeg", signature("jpg")).getStatus()).isEqualTo(200);
        assertThat(send(admin, get(DESIGN + "/signature")).getContentType()).isEqualTo("image/png");
    }

    @Test
    @DisplayName("kept when the design is saved or a style is made the default; removable, and then gone")
    void keptAndRemoved() throws Exception {
        assertThat(upload(admin, "sign.png", "image/png", signature("png")).getStatus()).isEqualTo(200);
        assertThat(send(admin, put(DESIGN).contentType(MediaType.APPLICATION_JSON).content("""
                {"brandColour":"#0D2B54","logoPosition":"HEADER_RIGHT","fields":["CLASS_SECTION"],
                 "staffFields":["EMPLOYEE_ID"],"look":"MODERN_UPRIGHT","staffLook":"CLASSIC"}""")).getStatus())
                .isEqualTo(200);
        assertThat(send(admin, post(DESIGN + "/default").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"look\":\"CLASSIC\"}")).getStatus()).isEqualTo(200);
        assertThat(send(admin, get(DESIGN + "/signature")).getStatus()).as("still there").isEqualTo(200);

        JsonNode removed = json.readTree(send(admin, delete(DESIGN + "/signature")).getContentAsString());
        assertThat(removed.get("cardSignatureUrl") == null || removed.get("cardSignatureUrl").isNull()).isTrue();
        assertThat(send(admin, get(DESIGN + "/signature")).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("never shown to another school: their admin gets nothing, and removing theirs leaves this one's")
    void otherSchool() throws Exception {
        assertThat(upload(admin, "sign.png", "image/png", signature("png")).getStatus()).isEqualTo(200);
        SchoolRef other = fixture.school("Other card signature");
        Long theirs = fixture.adminId(other);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", theirs);
        assertThat(send(theirs, get(DESIGN + "/signature")).getStatus()).isEqualTo(404);
        JsonNode theirView = json.readTree(send(theirs, get(DESIGN)).getContentAsString());
        assertThat(theirView.get("cardSignatureUrl") == null || theirView.get("cardSignatureUrl").isNull()).isTrue();
        send(theirs, delete(DESIGN + "/signature"));
        assertThat(send(admin, get(DESIGN + "/signature")).getStatus()).as("ours is still here").isEqualTo(200);
    }

    @Test
    @DisplayName("only those who may change the card design: a teacher is turned away (the principal may, since V77)")
    void sameAccess() throws Exception {
        Long principal = fixture.accountWithRoles(school, context.getBean(com.schoolmanagement.iam.role.RoleRepository.class)
                .findSystemRoleByCode("TEACHER").orElseThrow());
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", principal);
        assertThat(upload(principal, "sign.png", "image/png", signature("png")).getStatus()).isEqualTo(403);
    }

    // =====================================================================

    private MockHttpServletResponse upload(Long userId, String name, String type, byte[] content) throws Exception {
        return mvc.perform(multipart(DESIGN + "/signature").file(new MockMultipartFile("file", name, type, content))
                .header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse();
    }

    private MockHttpServletResponse send(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse();
    }

    private String token(Long userId) {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    /** Dark ink on white paper, as a scanned signature is. */
    private static byte[] signature(String format) throws Exception {
        BufferedImage image = new BufferedImage(400, 150, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, 400, 150);
        g.setColor(new java.awt.Color(20, 30, 90));
        g.setStroke(new java.awt.BasicStroke(6));
        g.drawLine(40, 100, 160, 40);
        g.drawLine(160, 40, 260, 110);
        g.drawLine(260, 110, 360, 50);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    /** The signature as a PNG with a text chunk (as cameras and editors add) slipped in before its end. */
    private static byte[] signatureWithHiddenText(String text) throws Exception {
        byte[] png = signature("png");
        byte[] data = ("Comment\0" + text).getBytes(StandardCharsets.ISO_8859_1);
        ByteArrayOutputStream chunk = new ByteArrayOutputStream();
        chunk.write(new byte[] {0, 0, (byte) (data.length >> 8), (byte) data.length});
        byte[] typeAndData = new byte[4 + data.length];
        System.arraycopy("tEXt".getBytes(StandardCharsets.US_ASCII), 0, typeAndData, 0, 4);
        System.arraycopy(data, 0, typeAndData, 4, data.length);
        chunk.write(typeAndData);
        CRC32 crc = new CRC32();
        crc.update(typeAndData);
        long c = crc.getValue();
        chunk.write(new byte[] {(byte) (c >> 24), (byte) (c >> 16), (byte) (c >> 8), (byte) c});
        int iend = png.length - 12;
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(png, 0, iend);
        result.write(chunk.toByteArray());
        result.write(png, iend, 12);
        return result.toByteArray();
    }
}
