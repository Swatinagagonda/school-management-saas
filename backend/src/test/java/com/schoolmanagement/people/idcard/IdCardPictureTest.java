package com.schoolmanagement.people.idcard;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.idcard.BuiltInDesigns.Kind;
import com.schoolmanagement.people.idcard.CardLayout.Layer;
import com.schoolmanagement.people.idcard.CardLayout.Type;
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
 * The school's own ID card picture (owner, 2026-12-03): a PNG or JPEG up to 2 MB, checked by what it is, re-saved
 * without hidden data, one for student cards and one for staff cards, kept with the school's own files and never shown
 * to another school; removable, putting cards that used it back to Classic. Student cards never get a QR code.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID cards: the school's own card picture")
class IdCardPictureTest {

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
        school = fixture.school("Card picture");
        admin = fixture.adminId(school);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", admin);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("a PNG is taken, re-saved without its hidden text, and shown back; the Print tab hears there is one")
    void uploadAndShow() throws Exception {
        MockHttpServletResponse reply = upload(admin, "STUDENT", "card.png", "image/png", pngWithHiddenText(600, 950, "SecretGpsSpot"));
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(200);
        JsonNode view = json.readTree(reply.getContentAsString());
        assertThat(view.get("studentPictureUrl").asText()).startsWith("/settings/id-card-design/picture/STUDENT");
        assertThat(view.get("staffPictureUrl") == null || view.get("staffPictureUrl").isNull()).as("staff is separate").isTrue();

        MockHttpServletResponse shown = send(admin, get(DESIGN + "/picture/STUDENT"));
        assertThat(shown.getStatus()).isEqualTo(200);
        assertThat(shown.getContentType()).isEqualTo("image/png");
        assertThat(new String(shown.getContentAsByteArray(), StandardCharsets.ISO_8859_1)).doesNotContain("SecretGpsSpot");
        assertThat(ImageIO.read(new java.io.ByteArrayInputStream(shown.getContentAsByteArray()))).isNotNull();

        assertThat(send(admin, get(DESIGN + "/picture/STAFF")).getStatus()).as("no staff picture yet").isEqualTo(404);
        JsonNode looks = json.readTree(send(admin, get("/api/v1/id-cards/looks")).getContentAsString());
        assertThat(looks.get("studentPicture").asBoolean()).isTrue();
        assertThat(looks.get("staffPicture").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("refused before anything is kept: WebP, a text file, more than 2 MB")
    void refused() throws Exception {
        byte[] webp = new byte[64];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, webp, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, webp, 8, 4);
        assertThat(upload(admin, "STUDENT", "card.webp", "image/webp", webp).getStatus()).as("WebP").isEqualTo(422);
        assertThat(upload(admin, "STUDENT", "card.png", "image/png", "not a picture".getBytes(StandardCharsets.UTF_8))
                .getStatus()).as("text named .png").isIn(400, 422);
        byte[] big = new byte[2 * 1024 * 1024 + 1];
        System.arraycopy(pngWithHiddenText(10, 10, "x"), 0, big, 0, 8);
        assertThat(upload(admin, "STUDENT", "big.png", "image/png", big).getStatus()).as("over 2 MB").isEqualTo(422);
        assertThat(send(admin, get(DESIGN + "/picture/STUDENT")).getStatus()).as("nothing kept").isEqualTo(404);
    }

    @Test
    @DisplayName("My own picture: refused until uploaded; then it saves and Try print makes a PDF; removing it goes back to Classic")
    void ownPictureLook() throws Exception {
        String chosen = design("OWN_PICTURE", "CLASSIC");
        assertThat(send(admin, put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(chosen)).getStatus())
                .as("no picture yet").isEqualTo(422);

        assertThat(upload(admin, "STUDENT", "card.jpg", "image/jpeg", jpeg(600, 950)).getStatus()).isEqualTo(200);
        assertThat(send(admin, put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(chosen)).getStatus()).isEqualTo(200);
        MockHttpServletResponse sample = send(admin, post(DESIGN + "/try-print").contentType(MediaType.APPLICATION_JSON)
                .content(chosen.replace("}", ",\"kind\":\"STUDENT\"}")));
        assertThat(sample.getStatus()).isEqualTo(200);
        assertThat(sample.getContentType()).isEqualTo("application/pdf");

        JsonNode removed = json.readTree(send(admin, delete(DESIGN + "/picture/STUDENT")).getContentAsString());
        assertThat(removed.get("look").asText()).isEqualTo("CLASSIC");
        assertThat(removed.get("studentPictureUrl") == null || removed.get("studentPictureUrl").isNull()).isTrue();
        assertThat(send(admin, get(DESIGN + "/picture/STUDENT")).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("printing a whole class in My own picture: every student's card has the picture and their own name")
    void everyStudentGetsThePicture() throws Exception {
        assertThat(upload(admin, "STUDENT", "card.jpg", "image/jpeg", jpeg(600, 950)).getStatus()).isEqualTo(200);
        List<String> names = new java.util.ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            names.add("Pupil" + (char) ('A' + i - 1));
            fixture.enrolled(school, names.getLast(), school.sectionA());
        }
        MockHttpServletResponse cards = send(admin, get("/api/v1/academics/sections/" + school.sectionA().id()
                + "/id-cards?look=OWN_PICTURE"));
        assertThat(cards.getStatus()).as(cards.getContentAsString()).isEqualTo(200);
        try (org.apache.pdfbox.pdmodel.PDDocument pdf = org.apache.pdfbox.Loader.loadPDF(cards.getContentAsByteArray())) {
            assertThat(pdf.getNumberOfPages()).as("more than one page").isGreaterThan(1);
            int pictures = 0;
            for (org.apache.pdfbox.pdmodel.PDPage page : pdf.getPages()) {
                pictures += pictureDraws(page);
            }
            assertThat(pictures).as("one picture per student card").isEqualTo(12);
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(pdf);
            assertThat(text).contains(names);
        }
    }

    @Test
    @DisplayName("a saved style on the picture background also puts the picture on every student's card")
    void everyStudentGetsThePictureInAStyle() throws Exception {
        assertThat(upload(admin, "STUDENT", "card.png", "image/png", pngWithHiddenText(600, 950, "x")).getStatus()).isEqualTo(200);
        for (int i = 1; i <= 3; i++) {
            fixture.enrolled(school, "Child" + (char) ('A' + i - 1), school.sectionA());
        }
        MockHttpServletResponse made = send(admin, post("/api/v1/settings/id-card-design/styles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"name\":\"On picture\",\"options\":{\"background\":\"PICTURE\"}}"));
        assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
        String id = json.readTree(made.getContentAsString()).get("id").asText();
        MockHttpServletResponse cards = send(admin, get("/api/v1/academics/sections/" + school.sectionA().id()
                + "/id-cards?look=STYLE:" + id));
        assertThat(cards.getStatus()).as(cards.getContentAsString()).isEqualTo(200);
        try (org.apache.pdfbox.pdmodel.PDDocument pdf = org.apache.pdfbox.Loader.loadPDF(cards.getContentAsByteArray())) {
            int pictures = 0;
            for (org.apache.pdfbox.pdmodel.PDPage page : pdf.getPages()) {
                pictures += pictureDraws(page);
            }
            assertThat(pictures).isEqualTo(3);
        }
    }

    /** How many times a page draws a picture (the children here have no photo and the school no logo). */
    private static int pictureDraws(org.apache.pdfbox.pdmodel.PDPage page) throws java.io.IOException {
        org.apache.pdfbox.pdfparser.PDFStreamParser parser = new org.apache.pdfbox.pdfparser.PDFStreamParser(page);
        List<Object> tokens = parser.parse();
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

    @Test
    @DisplayName("never shown to another school: their admin gets nothing, and removing theirs leaves this one's")
    void otherSchool() throws Exception {
        assertThat(upload(admin, "STAFF", "card.png", "image/png", pngWithHiddenText(600, 950, "x")).getStatus()).isEqualTo(200);
        SchoolRef other = fixture.school("Other card picture");
        Long theirs = fixture.adminId(other);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", theirs);
        assertThat(send(theirs, get(DESIGN + "/picture/STAFF")).getStatus()).isEqualTo(404);
        send(theirs, delete(DESIGN + "/picture/STAFF"));
        assertThat(send(admin, get(DESIGN + "/picture/STAFF")).getStatus()).as("ours is still here").isEqualTo(200);
    }

    @Test
    @DisplayName("the look itself: the picture fills the card; a student card never has a QR code or barcode, a staff back does")
    void noCodeOnStudentCards() {
        BuiltInDesigns.Style style = new BuiltInDesigns.Style("#0D2B54", "#F2B705", false,
                List.of("CLASS_SECTION", "ROLL_NUMBER", "VALID_TILL"), true);
        CardLayout student = BuiltInDesigns.ownPicture(Kind.STUDENT, style);
        assertThat(student.front().getFirst().type()).isEqualTo(Type.PICTURE);
        assertThat(layers(student)).noneMatch(l -> l.type() == Type.QR || l.type() == Type.BARCODE);
        CardLayout staff = BuiltInDesigns.ownPicture(Kind.STAFF, style);
        assertThat(staff.back()).anyMatch(l -> l.type() == Type.QR);
    }

    // =====================================================================

    private static List<Layer> layers(CardLayout layout) {
        List<Layer> all = new java.util.ArrayList<>(layout.front());
        if (layout.back() != null) {
            all.addAll(layout.back());
        }
        return all;
    }

    private static String design(String look, String staffLook) {
        return """
                {"brandColour":"#0D2B54","logoPosition":"HEADER_RIGHT","fields":["CLASS_SECTION","ROLL_NUMBER"],
                 "staffFields":["EMPLOYEE_ID"],"look":"%s","staffLook":"%s"}""".formatted(look, staffLook);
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
