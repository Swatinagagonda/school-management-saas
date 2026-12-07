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
import java.util.UUID;
import java.util.zip.CRC32;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * The ID card audit's first fixes (owner, 2026-12-06): an honest sample on previews and Try print (a made-up person,
 * no real child or member of staff); whether a printout is two-sided, for the print dialog's note; and a style whose
 * own picture was removed, flagged for the Print tab.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID cards: audit fixes, group 1")
class IdCardAuditFixesTest {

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
        school = fixture.school("Audit fixes");
        admin = fixture.adminId(school);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", admin);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("Try print shows a made-up sample, never a real child or member of staff of the school")
    void honestSample() throws Exception {
        fixture.enrolled(school, "Zarina", school.sectionA());
        fixture.teacher(school, "Urmila");
        for (String kind : List.of("STUDENT", "STAFF")) {
            String id = style(kind, "{}");
            MockHttpServletResponse sample = send(admin, post(DESIGN + "/styles/" + id + "/try-print"));
            assertThat(sample.getStatus()).isEqualTo(200);
            String text = text(sample.getContentAsByteArray());
            assertThat(text).as(kind).contains("STUDENT".equals(kind) ? "Sample Student" : "Sample Staff")
                    .doesNotContain("Zarina", "Urmila");
        }
        MockHttpServletResponse design = send(admin, post(DESIGN + "/try-print").contentType(MediaType.APPLICATION_JSON).content("""
                {"brandColour":"#0D2B54","logoPosition":"HEADER_RIGHT","fields":["CLASS_SECTION"],"staffFields":["EMPLOYEE_ID"],
                 "look":"MODERN_UPRIGHT","staffLook":"CLASSIC","kind":"STUDENT"}"""));
        assertThat(design.getStatus()).as(design.getContentAsString()).isEqualTo(200);
        assertThat(text(design.getContentAsByteArray())).contains("Sample Student").doesNotContain("Zarina");
    }

    @Test
    @DisplayName("the print preview says when the cards have a back (two-sided), and not when they do not")
    void twoSided() throws Exception {
        fixture.enrolled(school, "Kabir", school.sectionA());
        fixture.teacher(school, "Rekha");
        String withBack = style("STUDENT", "{\"back\":true}");
        String section = "/api/v1/academics/sections/" + school.sectionA().id() + "/id-cards/preview";
        assertThat(send(admin, get(section + "?look=STYLE:" + withBack)).getHeader("X-Two-Sided")).isEqualTo("true");
        assertThat(send(admin, get(section + "?look=CLASSIC")).getHeader("X-Two-Sided")).isEqualTo("false");
        String staffBack = style("STAFF", "{\"back\":true}");
        assertThat(send(admin, get("/api/v1/staff/id-cards/preview?look=STYLE:" + staffBack)).getHeader("X-Two-Sided"))
                .isEqualTo("true");
        assertThat(send(admin, get("/api/v1/staff/id-cards/preview?look=MODERN_UPRIGHT")).getHeader("X-Two-Sided"))
                .isEqualTo("false");
    }

    @Test
    @DisplayName("a style whose own front or back picture was removed is flagged for the Print tab")
    void pictureMissing() throws Exception {
        assertThat(upload(admin, "STUDENT", "card.jpg", "image/jpeg", jpeg(600, 950)).getStatus()).isEqualTo(200);
        assertThat(mvc.perform(multipart(DESIGN + "/back-picture/STUDENT").file(new MockMultipartFile("file", "b.jpg", "image/jpeg", jpeg(600, 950)))
                .header(HttpHeaders.AUTHORIZATION, token(admin))).andReturn().getResponse().getStatus()).isEqualTo(200);
        String front = style("STUDENT", "{\"background\":\"PICTURE\"}");
        String back = style("STUDENT", "{\"back\":true,\"backBackground\":\"PICTURE\"}");
        String plain = style("STUDENT", "{}");
        assertThat(missing(front)).isFalse();
        assertThat(missing(back)).isFalse();

        send(admin, delete(DESIGN + "/picture/STUDENT"));
        assertThat(missing(front)).isTrue();
        assertThat(missing(back)).isFalse();
        send(admin, delete(DESIGN + "/back-picture/STUDENT"));
        assertThat(missing(back)).isTrue();
        assertThat(missing(plain)).isFalse();
    }

    @Test
    @DisplayName("group 2: the print preview says how many have no photo")
    void withoutPhoto() throws Exception {
        fixture.enrolled(school, "Nikhil", school.sectionA());
        fixture.enrolled(school, "Pooja", school.sectionA());
        MockHttpServletResponse preview = send(admin, get("/api/v1/academics/sections/" + school.sectionA().id()
                + "/id-cards/preview?look=MODERN_UPRIGHT"));
        assertThat(preview.getStatus()).isEqualTo(200);
        assertThat(preview.getHeader("X-Without-Photo")).isEqualTo("2");
        fixture.teacher(school, "Gauri");
        assertThat(send(admin, get("/api/v1/staff/id-cards/preview")).getHeader("X-Without-Photo")).isEqualTo("1");
    }

    @Test
    @DisplayName("group 2: the Print tab's small preview of a design: a ready-made one or a card style, a made-up sample")
    void designPreview() throws Exception {
        fixture.enrolled(school, "Ishaan", school.sectionA());
        for (String look : List.of("CLASSIC", "MODERN_UPRIGHT", "MODERN_SIDEWAYS", "STYLE:" + style("STUDENT", "{\"back\":true}"))) {
            MockHttpServletResponse picture = send(admin, get("/api/v1/id-cards/looks/preview?kind=STUDENT&look=" + look));
            assertThat(picture.getStatus()).as(look).isEqualTo(200);
            assertThat(picture.getContentType()).isEqualTo("image/png");
        }
        assertThat(send(admin, get("/api/v1/id-cards/looks/preview?kind=STAFF&look=MODERN_UPRIGHT")).getStatus()).isEqualTo(200);
        String theirs = UUID.randomUUID().toString();
        assertThat(send(admin, get("/api/v1/id-cards/looks/preview?kind=STUDENT&look=STYLE:" + theirs)).getStatus()).isEqualTo(404);
        assertThat(mvc.perform(get("/api/v1/id-cards/looks/preview?kind=STUDENT")).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("group 2: the server says design, not look")
    void wording() throws Exception {
        MockHttpServletResponse odd = send(admin, put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(
                "{\"brandColour\":\"#0D2B54\",\"logoPosition\":\"HEADER_RIGHT\",\"fields\":[\"CLASS_SECTION\"],"
                        + "\"staffFields\":[\"EMPLOYEE_ID\"],\"look\":\"FANCY\",\"staffLook\":\"CLASSIC\"}"));
        assertThat(odd.getStatus()).isEqualTo(422);
        assertThat(odd.getContentAsString()).contains("Choose a design").doesNotContain("look");
    }

    @Test
    @DisplayName("the school name on its own line is saved for each kind, and kept when a picture is uploaded")
    void schoolNameSaved() throws Exception {
        MockHttpServletResponse saved = send(admin, put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(
                "{\"brandColour\":\"#0D2B54\",\"logoPosition\":\"HEADER_RIGHT\",\"fields\":[\"CLASS_SECTION\"],"
                        + "\"staffFields\":[\"EMPLOYEE_ID\"],\"look\":\"MODERN_UPRIGHT\",\"staffLook\":\"CLASSIC\","
                        + "\"schoolName\":\"OWN_LINE\"}"));
        assertThat(saved.getStatus()).as(saved.getContentAsString()).isEqualTo(200);
        JsonNode view = json.readTree(saved.getContentAsString());
        assertThat(view.get("schoolName").asText()).isEqualTo("OWN_LINE");
        assertThat(view.get("staffSchoolName").asText()).isEqualTo("BESIDE");
        assertThat(upload(admin, "STUDENT", "card.jpg", "image/jpeg", jpeg(600, 950)).getStatus()).isEqualTo(200);
        assertThat(json.readTree(send(admin, get(DESIGN)).getContentAsString()).get("schoolName").asText()).isEqualTo("OWN_LINE");
    }

    // =====================================================================

    private String style(String kind, String options) throws Exception {
        MockHttpServletResponse made = send(admin, post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"" + kind + "\",\"name\":\"S " + UUID.randomUUID().toString().substring(0, 8)
                        + "\",\"options\":" + options + "}"));
        assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
        return json.readTree(made.getContentAsString()).get("id").asText();
    }

    private boolean missing(String styleId) throws Exception {
        for (JsonNode s : json.readTree(send(admin, get("/api/v1/id-cards/looks")).getContentAsString()).get("styles")) {
            if (styleId.equals(s.get("id").asText())) {
                return s.get("pictureMissing").asBoolean();
            }
        }
        throw new AssertionError("no style " + styleId);
    }

    private static String text(byte[] pdf) throws Exception {
        try (org.apache.pdfbox.pdmodel.PDDocument doc = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            return new org.apache.pdfbox.text.PDFTextStripper().getText(doc);
        }
    }

    private MockHttpServletResponse upload(Long userId, String kind, String name, String type, byte[] content) throws Exception {
        return mvc.perform(multipart(DESIGN + "/picture/" + kind).file(new MockMultipartFile("file", name, type, content))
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
