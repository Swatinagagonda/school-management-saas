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
import java.util.List;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * The school's own back picture (owner, 2026-12-06): the same checks as the front picture -- a PNG or JPEG up to
 * 2 MB, checked by what it is, re-saved without hidden data, one for student cards and one for staff cards, kept with
 * the school's own files, never shown to another school, removable -- and kept when the rest of the design is saved.
 * On a saved style's back it fills the back on every card, the words on a white box; student cards never get a code.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID cards: the school's own back picture")
class IdCardBackPictureTest {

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
        school = fixture.school("Back picture");
        admin = fixture.adminId(school);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", admin);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("a PNG is taken, re-saved without its hidden text, and shown back; staff cards have their own; the front picture is apart")
    void uploadAndShow() throws Exception {
        MockHttpServletResponse reply = upload(admin, "STUDENT", "back.png", "image/png", pngWithHiddenText(600, 950, "SecretGpsSpot"));
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(200);
        JsonNode view = json.readTree(reply.getContentAsString());
        assertThat(view.get("studentBackPictureUrl").asText()).startsWith("/settings/id-card-design/back-picture/STUDENT");
        assertThat(view.get("staffBackPictureUrl") == null || view.get("staffBackPictureUrl").isNull()).isTrue();
        assertThat(view.get("studentPictureUrl") == null || view.get("studentPictureUrl").isNull()).as("the front is apart").isTrue();
        MockHttpServletResponse shown = send(admin, get(DESIGN + "/back-picture/STUDENT"));
        assertThat(shown.getStatus()).isEqualTo(200);
        assertThat(new String(shown.getContentAsByteArray(), StandardCharsets.ISO_8859_1)).doesNotContain("SecretGpsSpot");
        assertThat(ImageIO.read(new java.io.ByteArrayInputStream(shown.getContentAsByteArray()))).isNotNull();
        assertThat(send(admin, get(DESIGN + "/back-picture/STAFF")).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("refused before anything is kept: WebP, a text file, more than 2 MB")
    void refused() throws Exception {
        byte[] webp = new byte[64];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, webp, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, webp, 8, 4);
        assertThat(upload(admin, "STUDENT", "back.webp", "image/webp", webp).getStatus()).isEqualTo(422);
        assertThat(upload(admin, "STUDENT", "back.png", "image/png", "not a picture".getBytes(StandardCharsets.UTF_8))
                .getStatus()).isIn(400, 422);
        byte[] big = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy(pngWithHiddenText(10, 10, "x"), 0, big, 0, 8);
        assertThat(upload(admin, "STUDENT", "big.png", "image/png", big).getStatus()).isEqualTo(422);
        assertThat(send(admin, get(DESIGN + "/back-picture/STUDENT")).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("kept when the design is saved, a default is made, or the front picture changes; removable")
    void keptAndRemoved() throws Exception {
        assertThat(upload(admin, "STAFF", "back.jpg", "image/jpeg", jpeg(600, 950)).getStatus()).isEqualTo(200);
        assertThat(send(admin, put(DESIGN).contentType(MediaType.APPLICATION_JSON).content("""
                {"brandColour":"#0D2B54","logoPosition":"HEADER_RIGHT","fields":["CLASS_SECTION"],
                 "staffFields":["EMPLOYEE_ID"],"look":"MODERN_UPRIGHT","staffLook":"CLASSIC"}""")).getStatus()).isEqualTo(200);
        assertThat(send(admin, post(DESIGN + "/default").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STAFF\",\"look\":\"CLASSIC\"}")).getStatus()).isEqualTo(200);
        assertThat(mvc.perform(multipart(DESIGN + "/picture/STAFF").file(new MockMultipartFile("file", "front.jpg", "image/jpeg", jpeg(600, 950)))
                .header(HttpHeaders.AUTHORIZATION, token(admin))).andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(send(admin, get(DESIGN + "/back-picture/STAFF")).getStatus()).as("still there").isEqualTo(200);

        JsonNode removed = json.readTree(send(admin, delete(DESIGN + "/back-picture/STAFF")).getContentAsString());
        assertThat(removed.get("staffBackPictureUrl") == null || removed.get("staffBackPictureUrl").isNull()).isTrue();
        assertThat(send(admin, get(DESIGN + "/back-picture/STAFF")).getStatus()).isEqualTo(404);
        assertThat(send(admin, get(DESIGN + "/picture/STAFF")).getStatus()).as("the front picture stays").isEqualTo(200);
    }

    @Test
    @DisplayName("never shown to another school: their admin gets nothing, and removing theirs leaves this one's")
    void otherSchool() throws Exception {
        assertThat(upload(admin, "STUDENT", "back.png", "image/png", pngWithHiddenText(600, 950, "x")).getStatus()).isEqualTo(200);
        SchoolRef other = fixture.school("Other back picture");
        Long theirs = fixture.adminId(other);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", theirs);
        assertThat(send(theirs, get(DESIGN + "/back-picture/STUDENT")).getStatus()).isEqualTo(404);
        send(theirs, delete(DESIGN + "/back-picture/STUDENT"));
        assertThat(send(admin, get(DESIGN + "/back-picture/STUDENT")).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("a whole class in a style with My back picture: every card's back has the picture, and no student back has a code")
    void everyBackGetsThePicture() throws Exception {
        assertThat(upload(admin, "STUDENT", "back.jpg", "image/jpeg", jpeg(600, 950)).getStatus()).isEqualTo(200);
        for (int i = 1; i <= 4; i++) {
            fixture.enrolled(school, "Kid" + (char) ('A' + i - 1), school.sectionA());
        }
        MockHttpServletResponse made = send(admin, post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"name\":\"Back art\",\"options\":{\"back\":true,\"backBackground\":\"PICTURE\"}}"));
        assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
        assertThat(json.readTree(made.getContentAsString()).get("options").get("backBackground").asText()).isEqualTo("PICTURE");
        String id = json.readTree(made.getContentAsString()).get("id").asText();
        MockHttpServletResponse cards = send(admin, get("/api/v1/academics/sections/" + school.sectionA().id()
                + "/id-cards?look=STYLE:" + id));
        assertThat(cards.getStatus()).as(cards.getContentAsString()).isEqualTo(200);
        try (org.apache.pdfbox.pdmodel.PDDocument pdf = org.apache.pdfbox.Loader.loadPDF(cards.getContentAsByteArray())) {
            int pictures = 0;
            for (org.apache.pdfbox.pdmodel.PDPage page : pdf.getPages()) {
                pictures += imageDraws(page);
            }
            assertThat(pictures).as("one back picture per student").isEqualTo(4);
        }
        assertThat(send(admin, post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"name\":\"Odd\",\"options\":{\"backBackground\":\"GLITTER\"}}"))
                .getStatus()).isEqualTo(422);
    }

    @Test
    @DisplayName("all staff in a staff style with My back picture: every staff back has the picture and keeps its QR code")
    void everyStaffBackGetsThePicture() throws Exception {
        assertThat(upload(admin, "STAFF", "back.jpg", "image/jpeg", jpeg(600, 950)).getStatus()).isEqualTo(200);
        List<String> names = List.of("Anita", "Bharat", "Chitra");
        for (String name : names) {
            fixture.teacher(school, name);
        }
        Long working = TenantContext.runAs(school.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM staff WHERE deleted_at IS NULL", Long.class)));
        MockHttpServletResponse made = send(admin, post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STAFF\",\"name\":\"Staff back art\",\"options\":{\"back\":true,\"backBackground\":\"PICTURE\"}}"));
        assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
        String id = json.readTree(made.getContentAsString()).get("id").asText();
        MockHttpServletResponse cards = send(admin, get("/api/v1/staff/id-cards?look=STYLE:" + id));
        assertThat(cards.getStatus()).as(cards.getContentAsString()).isEqualTo(200);
        try (org.apache.pdfbox.pdmodel.PDDocument pdf = org.apache.pdfbox.Loader.loadPDF(cards.getContentAsByteArray())) {
            int pictures = 0;
            for (org.apache.pdfbox.pdmodel.PDPage page : pdf.getPages()) {
                pictures += imageDraws(page);
            }
            assertThat(working).isGreaterThanOrEqualTo(3);
            assertThat(pictures).as("one back picture per staff card").isEqualTo(working.intValue());
            assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf)).contains(names);
        }
        // Each staff back still carries its own check-in code.
        CardLayout layout = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STAFF,
                json.readValue(json.readTree(made.getContentAsString()).get("options").toString(), IdCardStyleOptions.class));
        assertThat(layout.back()).anyMatch(l -> l.type() == CardLayout.Type.QR).anyMatch(l -> "QR box".equals(l.name()));
    }

    /** How many pictures a page draws (the children here have no photo and the school no logo or signature). */
    private static int imageDraws(org.apache.pdfbox.pdmodel.PDPage page) throws java.io.IOException {
        List<Object> tokens = new org.apache.pdfbox.pdfparser.PDFStreamParser(page).parse();
        int draws = 0;
        for (int i = 1; i < tokens.size(); i++) {
            if (tokens.get(i) instanceof org.apache.pdfbox.contentstream.operator.Operator op && "Do".equals(op.getName())
                    && tokens.get(i - 1) instanceof org.apache.pdfbox.cos.COSName name
                    && page.getResources().getXObject(name) instanceof org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject) {
                draws++;
            }
        }
        return draws;
    }

    // =====================================================================



    private MockHttpServletResponse upload(Long userId, String kind, String name, String type, byte[] content) throws Exception {
        return mvc.perform(multipart(DESIGN + "/back-picture/" + kind).file(new MockMultipartFile("file", name, type, content))
                .header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse();
    }

    private MockHttpServletResponse send(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token(userId))).andReturn().getResponse();
    }

    private String token(Long userId) {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private static byte[] jpeg(int w, int h) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "jpg", out);
        return out.toByteArray();
    }

    /** A real PNG with a text chunk (as cameras and editors add) slipped in before its end. */
    private static byte[] pngWithHiddenText(int w, int h, String text) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", out);
        byte[] png = out.toByteArray();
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
