package com.schoolmanagement.people.idcard;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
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

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Saved card styles, step 1 (owner, 2026-12-03, V75): each school's own, walled off from every other school by the
 * database as well as the app; at most 20; options only. Who may use them is who may use the Design page today.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID card styles: saved copies")
class IdCardStyleTest {

    private static final String STYLES = "/api/v1/settings/id-card-design/styles";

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
    private Long adminA;
    private Long adminB;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        schoolA = fixture.school("Styles A");
        schoolB = fixture.school("Styles B");
        adminA = ready(fixture.adminId(schoolA));
        adminB = ready(fixture.adminId(schoolB));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("school B cannot see, change or remove school A's styles; A's style is unchanged")
    void otherSchool() throws Exception {
        UUID mine = create(adminA, "STUDENT", "Sports day");
        assertThat(body(adminB, get(STYLES))).doesNotContain(mine.toString(), "Sports day");
        assertThat(send(adminB, put(STYLES + "/" + mine).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Taken\",\"options\":{}}")).getStatus()).isEqualTo(404);
        assertThat(send(adminB, delete(STYLES + "/" + mine)).getStatus()).isEqualTo(404);
        assertThat(body(adminA, get(STYLES))).contains(mine.toString(), "Sports day").doesNotContain("Taken");
    }

    @Test
    @DisplayName("the database's own wall: with school B in view, A's row cannot be read, and B cannot write a row into A")
    void databaseWall() throws Exception {
        UUID mine = create(adminA, "STAFF", "Staff blue");
        Long seen = as(schoolB, () -> jdbc.queryForObject("SELECT COUNT(*) FROM id_card_styles WHERE uuid = ?", Long.class, mine));
        assertThat(seen).isZero();
        assertThatThrownBy(() -> as(schoolB, () -> jdbc.update("""
                INSERT INTO id_card_styles (uuid, school_id, kind, name, options, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, 'STUDENT', 'Sneaky', '{}'::jsonb, NOW(), NOW())""", schoolA.id())))
                .isInstanceOf(Exception.class);
        Long theirs = as(schoolA, () -> jdbc.queryForObject("SELECT COUNT(*) FROM id_card_styles WHERE name = 'Sneaky'", Long.class));
        assertThat(theirs).isZero();
    }

    @Test
    @DisplayName("at most 20 per school, said plainly; another school's count is its own")
    void twentyAtMost() throws Exception {
        for (int i = 1; i <= 20; i++) {
            create(adminA, i % 2 == 0 ? "STAFF" : "STUDENT", "Style " + i);
        }
        MockHttpServletResponse more = send(adminA, post(STYLES).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"name\":\"One more\",\"options\":{}}"));
        assertThat(more.getStatus()).isEqualTo(422);
        assertThat(more.getContentAsString()).contains("up to 20 card styles");
        assertThat(create(adminB, "STUDENT", "First of B")).isNotNull();
    }

    @Test
    @DisplayName("options only: an unknown option, a free position, a shape or detail not offered, unreadable text, a fourth line: refused")
    void optionsOnly() throws Exception {
        assertThat(save("{\"photoX\":12.5}")).as("a free position").isEqualTo(400);
        assertThat(save("{\"photoShape\":\"OVAL\"}")).as("a shape not offered").isEqualTo(422);
        assertThat(save("{\"details\":[\"QR_CODE\"]}")).as("a QR code is not a student card detail").isEqualTo(422);
        assertThat(save("{\"textColour\":\"#FFFFFF\",\"backgroundColour\":\"#FFFFFF\"}")).as("white on white").isEqualTo(422);
        assertThat(save("{\"customLines\":[\"a\",\"b\",\"c\",\"d\"]}")).as("four lines").isEqualTo(422);
        assertThat(save("{\"font\":\"COMIC\"}")).as("a font not offered").isEqualTo(422);
        // A good one is kept, tidied: the order chosen, each detail once.
        MockHttpServletResponse ok = send(adminA, post(STYLES).contentType(MediaType.APPLICATION_JSON).content("""
                {"kind":"STUDENT","name":"Tidy","options":{"details":["ROLL_NUMBER","CLASS_SECTION","ROLL_NUMBER"],
                 "photoShape":"ROUND","customLines":["  Be kind  ",""]}}"""));
        assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(201);
        JsonNode options = json.readTree(ok.getContentAsString()).get("options");
        assertThat(options.get("details")).extracting(JsonNode::asText).containsExactly("ROLL_NUMBER", "CLASS_SECTION");
        assertThat(options.get("customLines")).extracting(JsonNode::asText).containsExactly("Be kind");
    }

    @Test
    @DisplayName("who may use them is unchanged: the Design page's own permission; a branch admin with ID cards on, as today")
    void sameAccessAsToday() throws Exception {
        Long branch = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        Long principal = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        UUID campus = UUID.randomUUID();
        as(schoolA, () -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, 'North', ?, FALSE, TRUE, NOW(), NOW())""", campus, schoolA.id(), "N" + campus.toString().substring(0, 6)));
        UUID branchUuid = as(schoolA, () -> userRepository.findById(branch).orElseThrow().getUuid());

        // ID cards off: refused here exactly as on the Design page.
        TenantContext.runAs(schoolA.id(), () -> access.change(branchUuid, EnumSet.noneOf(AdminFeature.class), campus));
        TenantContext.clear();
        assertThat(send(branch, get("/api/v1/settings/id-card-design")).getStatus()).isEqualTo(403);
        assertThat(send(branch, get(STYLES)).getStatus()).isEqualTo(403);
        // ID cards on, as a branch admin: allowed here exactly as on the Design page.
        TenantContext.runAs(schoolA.id(), () -> access.change(branchUuid, EnumSet.of(AdminFeature.ID_CARDS), campus));
        TenantContext.clear();
        assertThat(send(branch, get("/api/v1/settings/id-card-design")).getStatus()).isEqualTo(200);
        assertThat(send(branch, get(STYLES)).getStatus()).isEqualTo(200);
        // The principal has every feature since V77 (owner, 2026-12-06): here as on the Design page.
        assertThat(send(principal, get("/api/v1/settings/id-card-design")).getStatus()).isEqualTo(200);
        assertThat(send(principal, get(STYLES)).getStatus()).isEqualTo(200);
    }

    // =====================================================================
    // Step 2 (2026-12-03): the design grid -- Make default, Try print, printing in a saved style
    // =====================================================================

    @Test
    @DisplayName("Make default on a saved style: it prints by default and the Print tab starts on it; a look made default again clears it")
    void makeDefault() throws Exception {
        UUID mine = create(adminA, "STUDENT", "Prize day");
        JsonNode view = json.readTree(body(adminA, post(STYLES + "/" + mine + "/default")));
        assertThat(view.get("studentStyle").asText()).isEqualTo(mine.toString());
        assertThat(view.get("staffStyle") == null || view.get("staffStyle").isNull()).as("staff cards apart").isTrue();
        JsonNode looks = json.readTree(body(adminA, get("/api/v1/id-cards/looks")));
        assertThat(looks.get("studentStyle").asText()).isEqualTo(mine.toString());
        assertThat(looks.get("styles").toString()).contains("Prize day");

        JsonNode back = json.readTree(body(adminA, post("/api/v1/settings/id-card-design/default")
                .contentType(MediaType.APPLICATION_JSON).content("{\"kind\":\"STUDENT\",\"look\":\"MODERN_SIDEWAYS\"}")));
        assertThat(back.get("look").asText()).isEqualTo("MODERN_SIDEWAYS");
        assertThat(back.get("studentStyle") == null || back.get("studentStyle").isNull()).isTrue();
    }

    @Test
    @DisplayName("deleting the style that prints puts the look back; another school cannot make A's style its default or try it")
    void deleteDefaultAndOtherSchool() throws Exception {
        UUID mine = create(adminA, "STAFF", "Staff gala");
        body(adminA, post(STYLES + "/" + mine + "/default"));
        assertThat(send(adminB, post(STYLES + "/" + mine + "/default")).getStatus()).isEqualTo(404);
        assertThat(send(adminB, post(STYLES + "/" + mine + "/try-print")).getStatus()).isEqualTo(404);

        assertThat(send(adminA, delete(STYLES + "/" + mine)).getStatus()).isEqualTo(204);
        JsonNode view = json.readTree(body(adminA, get("/api/v1/settings/id-card-design")));
        assertThat(view.get("staffStyle") == null || view.get("staffStyle").isNull()).isTrue();
    }

    @Test
    @DisplayName("Try print on a saved style makes one sample card; a section prints in a saved style picked on the Print tab")
    void printing() throws Exception {
        UUID mine = createWith(adminA, "STUDENT", "Sideways blue",
                "{\"orientation\":\"SIDEWAYS\",\"details\":[\"CLASS_SECTION\",\"ROLL_NUMBER\"],\"photoShape\":\"ROUND\",\"back\":true}");
        MockHttpServletResponse sample = send(adminA, post(STYLES + "/" + mine + "/try-print"));
        assertThat(sample.getStatus()).isEqualTo(200);
        assertThat(sample.getContentType()).isEqualTo("application/pdf");

        fixture.enrolled(schoolA, "Asha", schoolA.sectionA());
        MockHttpServletResponse cards = send(adminA, get("/api/v1/academics/sections/" + schoolA.sectionA().id()
                + "/id-cards?look=STYLE:" + mine));
        assertThat(cards.getStatus()).as(cards.getContentAsString()).isEqualTo(200);
        assertThat(cards.getContentType()).isEqualTo("application/pdf");
        // A staff style is not for student cards; another school's style is not found.
        UUID staffStyle = create(adminA, "STAFF", "Staff only");
        assertThat(send(adminA, get("/api/v1/academics/sections/" + schoolA.sectionA().id() + "/id-cards?look=STYLE:" + staffStyle))
                .getStatus()).isEqualTo(404);
        UUID theirs = create(adminB, "STUDENT", "Theirs");
        assertThat(send(adminA, get("/api/v1/academics/sections/" + schoolA.sectionA().id() + "/id-cards?look=STYLE:" + theirs))
                .getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("easy flow step 6, Use for printing: one call saves the style and makes it the default")
    void useForPrinting() throws Exception {
        UUID mine = createWith(adminA, "STUDENT", "Prize day", "{\"orientation\":\"UPRIGHT\"}");
        MockHttpServletResponse used = send(adminA, put(STYLES + "/" + mine + "/use").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Prize night\",\"options\":{\"orientation\":\"SIDEWAYS\"}}"));
        assertThat(used.getStatus()).as(used.getContentAsString()).isEqualTo(200);
        assertThat(json.readTree(used.getContentAsString()).get("studentStyle").asText()).isEqualTo(mine.toString());
        JsonNode saved = styleNamed(adminA, "Prize night");
        assertThat(saved.get("options").get("orientation").asText()).isEqualTo("SIDEWAYS");
        assertThat(json.readTree(send(adminA, get("/api/v1/settings/id-card-design")).getContentAsString())
                .get("studentStyle").asText()).isEqualTo(mine.toString());
    }

    @Test
    @DisplayName("easy flow step 6: if the save is refused, nothing is kept -- not the change, not the default")
    void useForPrintingAllOrNothing() throws Exception {
        UUID mine = createWith(adminA, "STUDENT", "Prize day", "{\"orientation\":\"UPRIGHT\"}");
        create(adminA, "STUDENT", "Gala");
        MockHttpServletResponse clash = send(adminA, put(STYLES + "/" + mine + "/use").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Gala\",\"options\":{\"orientation\":\"SIDEWAYS\"}}"));
        assertThat(clash.getStatus()).isEqualTo(422);
        MockHttpServletResponse unreadable = send(adminA, put(STYLES + "/" + mine + "/use").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Prize day\",\"options\":{\"textColour\":\"#FEFEFE\"}}"));
        assertThat(unreadable.getStatus()).isEqualTo(422);
        assertThat(styleNamed(adminA, "Prize day").get("options").get("orientation").asText()).isEqualTo("UPRIGHT");
        JsonNode designNow = json.readTree(send(adminA, get("/api/v1/settings/id-card-design")).getContentAsString());
        assertThat(designNow.get("studentStyle") == null || designNow.get("studentStyle").isNull()).as("no default set").isTrue();
    }

    @Test
    @DisplayName("easy flow step 6: only those who may change the card design; never another school's style")
    void useForPrintingAccess() throws Exception {
        UUID mine = create(adminA, "STUDENT", "Prize day");
        // A teacher does not design cards (the principal may, since V77).
        Long principal = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("TEACHER").orElseThrow()));
        assertThat(send(principal, put(STYLES + "/" + mine + "/use").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Prize day\",\"options\":{}}")).getStatus()).isEqualTo(403);
        assertThat(send(adminB, put(STYLES + "/" + mine + "/use").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Prize day\",\"options\":{}}")).getStatus()).isEqualTo(404);
        JsonNode theirs = json.readTree(send(adminB, get("/api/v1/settings/id-card-design")).getContentAsString());
        assertThat(theirs.get("studentStyle") == null || theirs.get("studentStyle").isNull()).isTrue();
    }

    // =====================================================================
    // Drafts (owner, 2026-12-12, V93, first V80: "after editing keep draft option")
    // =====================================================================

    @Test
    @DisplayName("Save as draft keeps the changes apart: the style and what prints stay as they were; Save takes the draft in")
    void draftKeptApart() throws Exception {
        UUID mine = createWith(adminA, "STUDENT", "Annual day", "{\"mainColour\":\"#0D2B54\"}");
        body(adminA, post(STYLES + "/" + mine + "/default"));
        MockHttpServletResponse draft = send(adminA, put(STYLES + "/" + mine + "/draft").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Annual day new\",\"options\":{\"mainColour\":\"#7A1F2B\"}}"));
        assertThat(draft.getStatus()).as(draft.getContentAsString()).isEqualTo(200);

        JsonNode style = styleNamed(adminA, "Annual day");
        assertThat(style.get("options").get("mainColour").asText()).isEqualTo("#0D2B54");
        assertThat(style.get("draft").get("name").asText()).isEqualTo("Annual day new");
        assertThat(style.get("draft").get("options").get("mainColour").asText()).isEqualTo("#7A1F2B");
        assertThat(style.get("draft").get("savedAt").isNull()).isFalse();
        // Still the one that prints, as saved.
        assertThat(json.readTree(body(adminA, get("/api/v1/settings/id-card-design"))).get("studentStyle").asText())
                .isEqualTo(mine.toString());

        // A draft is checked like a save.
        assertThat(send(adminA, put(STYLES + "/" + mine + "/draft").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Annual day\",\"options\":{\"photoShape\":\"OVAL\"}}")).getStatus()).isEqualTo(422);

        // Saving the style takes the draft's changes in; the draft is gone.
        assertThat(send(adminA, put(STYLES + "/" + mine).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Annual day new\",\"options\":{\"mainColour\":\"#7A1F2B\"}}")).getStatus()).isEqualTo(200);
        JsonNode saved = styleNamed(adminA, "Annual day new");
        assertThat(saved.get("options").get("mainColour").asText()).isEqualTo("#7A1F2B");
        assertThat(saved.get("draft") == null || saved.get("draft").isNull()).isTrue();
    }

    @Test
    @DisplayName("Discard draft leaves the style as saved; another school can neither save nor discard A's draft")
    void draftDiscardAndWall() throws Exception {
        UUID mine = createWith(adminA, "STAFF", "Staff draft", "{\"mainColour\":\"#0D2B54\"}");
        String change = "{\"name\":\"Staff draft\",\"options\":{\"mainColour\":\"#7A1F2B\"}}";
        assertThat(send(adminB, put(STYLES + "/" + mine + "/draft").contentType(MediaType.APPLICATION_JSON).content(change))
                .getStatus()).isEqualTo(404);
        body(adminA, put(STYLES + "/" + mine + "/draft").contentType(MediaType.APPLICATION_JSON).content(change));
        assertThat(send(adminB, delete(STYLES + "/" + mine + "/draft")).getStatus()).isEqualTo(404);
        assertThat(styleNamed(adminA, "Staff draft").get("draft").isNull()).isFalse();

        JsonNode after = json.readTree(body(adminA, delete(STYLES + "/" + mine + "/draft")));
        assertThat(after.get("draft") == null || after.get("draft").isNull()).isTrue();
        assertThat(after.get("options").get("mainColour").asText()).isEqualTo("#0D2B54");
    }

    @Test
    @DisplayName("every ready-made design can be laid out item by item, in the style's colours, the same ids each time")
    void readyMadeLaidOut() throws Exception {
        for (String look : List.of("CLASSIC", "MODERN_UPRIGHT", "MODERN_SIDEWAYS")) {
            String request = "{\"kind\":\"STUDENT\",\"options\":{\"base\":\"" + look
                    + "\",\"mainColour\":\"#7A1F2B\",\"secondColour\":\"#B91C1C\"}}";
            MockHttpServletResponse first = send(adminA, post(STYLES + "/layout").contentType(MediaType.APPLICATION_JSON).content(request));
            assertThat(first.getStatus()).as(look + ": " + first.getContentAsString()).isEqualTo(200);
            JsonNode a = json.readTree(first.getContentAsString());
            JsonNode b = json.readTree(body(adminA, post(STYLES + "/layout").contentType(MediaType.APPLICATION_JSON).content(request)));
            List<String> ids = new java.util.ArrayList<>();
            a.get("front").forEach(l -> ids.add(l.get("id").asText()));
            List<String> again = new java.util.ArrayList<>();
            b.get("front").forEach(l -> again.add(l.get("id").asText()));
            assertThat(ids).as(look).isEqualTo(again).doesNotHaveDuplicates();
            assertThat(a.get("front").toString()).as(look).contains("#7A1F2B", "#B91C1C");
        }
        // My own picture (2026-12-12): the picture, and the school's name on it in its own colour when chosen.
        JsonNode own = json.readTree(body(adminA, post(STYLES + "/layout").contentType(MediaType.APPLICATION_JSON).content(
                "{\"kind\":\"STUDENT\",\"options\":{\"base\":\"OWN_PICTURE\",\"background\":\"PICTURE\","
                        + "\"pictureHeader\":true,\"headerColour\":\"#7A1F2B\"}}")));
        assertThat(own.get("front").toString()).contains("PICTURE", "SCHOOL_NAME", "#7A1F2B");
    }

    private JsonNode styleNamed(Long admin, String name) throws Exception {
        for (JsonNode style : json.readTree(send(admin, get(STYLES)).getContentAsString())) {
            if (name.equals(style.get("name").asText())) {
                return style;
            }
        }
        throw new AssertionError("no style called " + name);
    }

    @Test
    @DisplayName("step 8, the Print tab's Staff panel: staff cards print in a staff style; a student style is not for staff cards")
    void staffPanel() throws Exception {
        fixture.teacher(schoolA, "Meera");
        UUID staffStyle = createWith(adminA, "STAFF", "Staff gala", "{\"orientation\":\"SIDEWAYS\",\"back\":true}");
        MockHttpServletResponse cards = send(adminA, get("/api/v1/staff/id-cards?look=STYLE:" + staffStyle + "&validFor=ONE_YEAR"));
        assertThat(cards.getStatus()).as(cards.getContentAsString()).isEqualTo(200);
        assertThat(cards.getContentType()).isEqualTo("application/pdf");
        assertThat(send(adminA, get("/api/v1/staff/id-cards/preview?look=STYLE:" + staffStyle)).getStatus()).isEqualTo(200);
        UUID studentStyle = create(adminA, "STUDENT", "Students only");
        assertThat(send(adminA, get("/api/v1/staff/id-cards?look=STYLE:" + studentStyle)).getStatus()).isEqualTo(404);
        UUID theirs = create(adminB, "STAFF", "Their staff");
        assertThat(send(adminA, get("/api/v1/staff/id-cards?look=STYLE:" + theirs)).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("a student card in a saved style never has a QR code or barcode, whatever its options; a staff back keeps its QR")
    void noCodeOnStudentStyles() {
        for (String orientation : java.util.List.of("UPRIGHT", "SIDEWAYS")) {
            for (String background : java.util.List.of("PLAIN", "PICTURE")) {
                IdCardStyleOptions options = new IdCardStyleOptions(orientation, null, null, null, null, background, null,
                        java.util.List.of("CLASS_SECTION"), null, "ROUND", null, null, true, "LEFT", null, true, null, null,
                        true, null, null);
                CardLayout student = IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STUDENT, options);
                java.util.List<CardLayout.Layer> all = new java.util.ArrayList<>(student.front());
                all.addAll(student.back());
                assertThat(all).noneMatch(l -> l.type() == CardLayout.Type.QR || l.type() == CardLayout.Type.BARCODE);
                assertThat(IdCardStyleRenderer.layout(BuiltInDesigns.Kind.STAFF, options).back())
                        .anyMatch(l -> l.type() == CardLayout.Type.QR);
            }
        }
    }

    @Test
    @DisplayName("step 3, the editor's live preview: a picture of the front, the back only when on, options checked, Design page permission")
    void livePreview() throws Exception {
        MockHttpServletResponse front = send(adminA, post(STYLES + "/preview").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"options\":{\"orientation\":\"SIDEWAYS\",\"mainColour\":\"#7A1F2B\"},\"side\":\"FRONT\"}"));
        assertThat(front.getStatus()).as(front.getContentAsString()).isEqualTo(200);
        assertThat(front.getContentType()).isEqualTo("image/png");
        assertThat(send(adminA, post(STYLES + "/preview").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STAFF\",\"options\":{\"back\":true},\"side\":\"BACK\"}")).getStatus()).isEqualTo(200);
        assertThat(send(adminA, post(STYLES + "/preview").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"options\":{\"back\":false},\"side\":\"BACK\"}")).getStatus())
                .as("no back to show").isEqualTo(422);
        assertThat(send(adminA, post(STYLES + "/preview").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"options\":{\"photoShape\":\"OVAL\"}}")).getStatus())
                .as("checked like a save").isEqualTo(422);
        // A teacher does not design cards (the principal may, since V77).
        Long principal = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("TEACHER").orElseThrow()));
        assertThat(send(principal, post(STYLES + "/preview").contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"options\":{}}")).getStatus()).isEqualTo(403);
    }

    private UUID createWith(Long admin, String kind, String name, String options) throws Exception {
        MockHttpServletResponse reply = send(admin, post(STYLES).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"" + kind + "\",\"name\":\"" + name + "\",\"options\":" + options + "}"));
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(201);
        return UUID.fromString(json.readTree(reply.getContentAsString()).get("id").asText());
    }

    // =====================================================================

    private int save(String options) throws Exception {
        return send(adminA, post(STYLES).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"STUDENT\",\"name\":\"Try " + UUID.randomUUID().toString().substring(0, 6)
                        + "\",\"options\":" + options + "}")).getStatus();
    }

    private UUID create(Long admin, String kind, String name) throws Exception {
        MockHttpServletResponse reply = send(admin, post(STYLES).contentType(MediaType.APPLICATION_JSON)
                .content("{\"kind\":\"" + kind + "\",\"name\":\"" + name + "\",\"options\":{}}"));
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(201);
        return UUID.fromString(json.readTree(reply.getContentAsString()).get("id").asText());
    }

    private Long ready(Long userId) {
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", userId);
        return userId;
    }

    private <T> T as(SchoolRef school, Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }

    private String body(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        return send(userId, request).getContentAsString();
    }

    private MockHttpServletResponse send(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }
}
