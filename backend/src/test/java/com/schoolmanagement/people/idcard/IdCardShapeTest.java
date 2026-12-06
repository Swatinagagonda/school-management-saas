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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Photo shape and text size (owner, 2026-12-03, Layer 2): round or square photo, normal or large name and details, for
 * the Modern looks and the school's own picture, each kind apart. The header and the back stay as they are; Classic
 * keeps its own drawing; anything else is refused.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID cards: photo shape and text size")
class IdCardShapeTest {

    private static final String DESIGN = "/api/v1/settings/id-card-design";
    private static final BuiltInDesigns.Style PLAIN = new BuiltInDesigns.Style("#0D2B54", "#F2B705", false,
            List.of("CLASS_SECTION", "ROLL_NUMBER", "VALID_TILL"), true);
    private static final BuiltInDesigns.Style ROUND_LARGE = new BuiltInDesigns.Style("#0D2B54", "#F2B705", false,
            List.of("CLASS_SECTION", "ROLL_NUMBER", "VALID_TILL"), true, true, true);

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("round: the photo becomes the largest circle in its place, centred; square and normal leave the look as it was")
    void roundPhoto() {
        for (Kind kind : Kind.values()) {
            for (CardLayout plain : List.of(BuiltInDesigns.upright(kind, PLAIN), BuiltInDesigns.sideways(kind, PLAIN),
                    BuiltInDesigns.ownPicture(kind, PLAIN))) {
                assertThat(BuiltInDesigns.shaped(plain, PLAIN)).as("nothing chosen: unchanged").isSameAs(plain);
                Layer before = photo(plain);
                Layer after = photo(BuiltInDesigns.shaped(plain, ROUND_LARGE));
                assertThat(after.shape()).isEqualTo("CIRCLE");
                assertThat(after.w()).isEqualTo(after.h()).isEqualTo(Math.min(before.w(), before.h()));
                assertThat(after.x() + after.w() / 2).isCloseTo(before.x() + before.w() / 2, org.assertj.core.data.Offset.offset(0.001));
            }
        }
    }

    @Test
    @DisplayName("large: the name, its line and the details are 15% larger; the school name, the title and the back are not")
    void largeText() {
        CardLayout plain = BuiltInDesigns.upright(Kind.STUDENT, PLAIN);
        CardLayout large = BuiltInDesigns.shaped(plain, ROUND_LARGE);
        assertThat(size(large, "Name")).isCloseTo(size(plain, "Name") * BuiltInDesigns.LARGE_TEXT, org.assertj.core.data.Offset.offset(0.001));
        assertThat(size(large, "Class")).isGreaterThan(size(plain, "Class"));
        assertThat(size(large, "ROLL NO")).isGreaterThan(size(plain, "ROLL NO"));
        assertThat(size(large, "School name")).isEqualTo(size(plain, "School name"));
        assertThat(size(large, "Card title")).isEqualTo(size(plain, "Card title"));
        assertThat(large.back()).isEqualTo(plain.back());
    }

    @Test
    @DisplayName("saved per kind and shown back; Try print makes the card; a shape or size that does not exist is refused")
    void savedAndChecked() throws Exception {
        PortalFixture fixture = new PortalFixture(context);
        SchoolRef school = fixture.school("Card shape");
        Long admin = fixture.adminId(school);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", admin);

        MockHttpServletResponse saved = send(admin, put(DESIGN).contentType(MediaType.APPLICATION_JSON)
                .content(design("ROUND", "SQUARE", "LARGE", "NORMAL")));
        assertThat(saved.getStatus()).as(saved.getContentAsString()).isEqualTo(200);
        JsonNode view = json.readTree(saved.getContentAsString());
        assertThat(view.get("photoShape").asText()).isEqualTo("ROUND");
        assertThat(view.get("staffPhotoShape").asText()).isEqualTo("SQUARE");
        assertThat(view.get("textSize").asText()).isEqualTo("LARGE");
        assertThat(view.get("staffTextSize").asText()).isEqualTo("NORMAL");

        MockHttpServletResponse sample = send(admin, post(DESIGN + "/try-print").contentType(MediaType.APPLICATION_JSON)
                .content(design("ROUND", "ROUND", "LARGE", "LARGE").replace("}", ",\"kind\":\"STAFF\"}")));
        assertThat(sample.getStatus()).isEqualTo(200);
        assertThat(sample.getContentType()).isEqualTo("application/pdf");

        assertThat(send(admin, put(DESIGN).contentType(MediaType.APPLICATION_JSON)
                .content(design("OVAL", "SQUARE", "NORMAL", "NORMAL"))).getStatus()).isEqualTo(422);
        assertThat(send(admin, put(DESIGN).contentType(MediaType.APPLICATION_JSON)
                .content(design("SQUARE", "SQUARE", "HUGE", "NORMAL"))).getStatus()).isEqualTo(422);
    }

    // =====================================================================

    private static Layer photo(CardLayout layout) {
        return layout.front().stream().filter(l -> l.type() == Type.PHOTO).findFirst().orElseThrow();
    }

    private static double size(CardLayout layout, String name) {
        return layout.front().stream().filter(l -> name.equals(l.name()) && l.type() != Type.RECT)
                .findFirst().orElseThrow(() -> new AssertionError("no layer " + name)).size();
    }

    private static String design(String shape, String staffShape, String size, String staffSize) {
        return """
                {"brandColour":"#0D2B54","logoPosition":"HEADER_RIGHT","fields":["CLASS_SECTION","ROLL_NUMBER"],
                 "staffFields":["EMPLOYEE_ID"],"look":"MODERN_UPRIGHT","staffLook":"MODERN_SIDEWAYS",
                 "photoShape":"%s","staffPhotoShape":"%s","textSize":"%s","staffTextSize":"%s"}"""
                .formatted(shape, staffShape, size, staffSize);
    }

    private MockHttpServletResponse send(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }
}
