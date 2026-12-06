package com.schoolmanagement.people.idcard;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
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
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * A member of staff's further card details (owner, 2026-12-06, step B2): date of birth, phone, email, qualification,
 * teaching or not, home address and the academic year. Each off until the school turns it on; at most six on a card;
 * student cards cannot show them; samples are made up. Never salary or Aadhaar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID cards: a member of staff's further details")
class IdCardStaffDetailsTest {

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
        school = fixture.school("Staff details");
        admin = fixture.adminId(school);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", admin);
        Long meera = fixture.teacher(school, "Meera");
        as(() -> jdbc.update("""
                UPDATE staff SET date_of_birth = DATE '1988-11-02', phone = '98450 44444', email = 'meera.t@example.test',
                       qualification = 'M.Sc., B.Ed.', staff_type = 'TEACHING', address = '7 Hill View', city = 'Mysuru'
                 WHERE user_id = ?""", meera));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("offered on the Design page, all off: the default staff details are the same five as always; never salary")
    void offeredOff() throws Exception {
        JsonNode view = json.readTree(send(get(DESIGN)).getContentAsString());
        List<String> offered = json.convertValue(view.get("choices").get("staffFields"), new tools.jackson.core.type.TypeReference<List<String>>() { });
        assertThat(offered).contains("DATE_OF_BIRTH", "STAFF_PHONE", "EMAIL", "QUALIFICATION", "STAFF_TYPE", "HOME_ADDRESS",
                "ACADEMIC_YEAR");
        assertThat(offered).noneMatch(f -> f.contains("SALARY") || f.contains("AADHAAR") || f.contains("FATHER"));
        assertThat(json.convertValue(view.get("staffFields"), new tools.jackson.core.type.TypeReference<List<String>>() { }))
                .containsExactly("EMPLOYEE_ID", "DEPARTMENT", "BLOOD_GROUP", "JOINING_DATE", "VALID_TILL");
    }

    @Test
    @DisplayName("chosen on a Modern design, all staff cards print them from each record")
    void modernPrints() throws Exception {
        save("MODERN_UPRIGHT", "[\"EMPLOYEE_ID\",\"DATE_OF_BIRTH\",\"STAFF_PHONE\",\"EMAIL\",\"QUALIFICATION\",\"STAFF_TYPE\"]");
        String text = staffText(null);
        assertThat(text).contains("02-11-1988", "98450 44444", "meera.t@example.test", "M.Sc., B.Ed.", "Teaching");
        assertThat(text).as("not chosen, not printed").doesNotContain("7 Hill View");
    }

    @Test
    @DisplayName("on Classic too, and in a saved staff style: the home address and the academic year")
    void classicAndStyle() throws Exception {
        save("CLASSIC", "[\"EMPLOYEE_ID\",\"HOME_ADDRESS\",\"ACADEMIC_YEAR\"]");
        assertThat(staffText(null)).contains("7 Hill View, Mysuru");
        MockHttpServletResponse made = send(post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON).content(
                "{\"kind\":\"STAFF\",\"name\":\"Full\",\"options\":{\"details\":[\"EMAIL\",\"STAFF_PHONE\"]}}"));
        assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
        String id = json.readTree(made.getContentAsString()).get("id").asText();
        assertThat(staffText("STYLE:" + id)).contains("meera.t@example.test", "98450 44444");
    }

    @Test
    @DisplayName("at most six on a staff card; a student card cannot show a staff member's phone or email")
    void limits() throws Exception {
        MockHttpServletResponse seven = send(put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(design("MODERN_UPRIGHT",
                "[\"EMPLOYEE_ID\",\"DEPARTMENT\",\"BLOOD_GROUP\",\"JOINING_DATE\",\"VALID_TILL\",\"EMAIL\",\"STAFF_PHONE\"]")));
        assertThat(seven.getStatus()).isEqualTo(422);
        assertThat(seven.getContentAsString()).contains("up to 6 details");
        assertThat(send(post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON).content(
                "{\"kind\":\"STUDENT\",\"name\":\"Odd\",\"options\":{\"details\":[\"STAFF_PHONE\"]}}")).getStatus()).isEqualTo(422);
        assertThat(send(post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON).content(
                "{\"kind\":\"STUDENT\",\"name\":\"Odd 2\",\"options\":{\"details\":[\"EMAIL\"]}}")).getStatus()).isEqualTo(422);
    }

    @Test
    @DisplayName("a sample staff card (Try print, the editor's preview) shows made-up further details, never the real person's")
    void sampleIsMadeUp() throws Exception {
        MockHttpServletResponse made = send(post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON).content(
                "{\"kind\":\"STAFF\",\"name\":\"Sample\",\"options\":{\"details\":[\"DATE_OF_BIRTH\",\"STAFF_PHONE\",\"EMAIL\"]}}"));
        String id = json.readTree(made.getContentAsString()).get("id").asText();
        MockHttpServletResponse sample = send(post(DESIGN + "/styles/" + id + "/try-print"));
        assertThat(sample.getStatus()).isEqualTo(200);
        try (PDDocument pdf = Loader.loadPDF(sample.getContentAsByteArray())) {
            String text = new PDFTextStripper().getText(pdf);
            assertThat(text).contains("20-05-1988", "98450 00002", "teacher@example.com");
            assertThat(text).doesNotContain("02-11-1988", "98450 44444", "meera.t@example.test");
        }
    }

    // =====================================================================

    private void save(String look, String fields) throws Exception {
        MockHttpServletResponse saved = send(put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(design(look, fields)));
        assertThat(saved.getStatus()).as(saved.getContentAsString()).isEqualTo(200);
    }

    private static String design(String look, String fields) {
        return """
                {"brandColour":"#0D2B54","logoPosition":"HEADER_RIGHT","fields":["CLASS_SECTION"],"staffFields":%s,
                 "look":"CLASSIC","staffLook":"%s"}""".formatted(fields, look);
    }

    private String staffText(String look) throws Exception {
        MockHttpServletResponse cards = send(get("/api/v1/staff/id-cards" + (look == null ? "" : "?look=" + look)));
        assertThat(cards.getStatus()).as(cards.getContentAsString()).isEqualTo(200);
        try (PDDocument pdf = Loader.loadPDF(cards.getContentAsByteArray())) {
            return new PDFTextStripper().getText(pdf);
        }
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(admin).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }
}
