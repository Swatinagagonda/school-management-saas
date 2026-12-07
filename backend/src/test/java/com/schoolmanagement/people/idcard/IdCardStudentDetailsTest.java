package com.schoolmanagement.people.idcard;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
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
 * A child's further card details (owner, 2026-12-06, step B1): date of birth, admission number, gender, the child's
 * phone, father's and mother's names, the parent phone, the emergency contact, the home address and the academic
 * year. Each off until the school turns it on; at most six on a card; staff cards cannot show them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID cards: a child's further details")
class IdCardStudentDetailsTest {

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
    private StudentRef asha;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Further details");
        admin = fixture.adminId(school);
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", admin);
        asha = fixture.enrolled(school, "Asha", school.sectionA());
        as(() -> jdbc.update("""
                UPDATE students SET date_of_birth = DATE '2014-03-20', gender = 'FEMALE', phone = '98450 11111',
                       address = '12 Lake Road', city = 'Mysuru' WHERE id = ?""", asha.id()));
        GuardianRef father = fixture.guardianOf(school, asha, "Ramesh");
        GuardianRef mother = fixture.guardianOf(school, asha, "Lakshmi");
        as(() -> jdbc.update("UPDATE guardians SET last_name = 'Rao', phone = '98450 22222' WHERE id = ?", father.guardianId()));
        as(() -> jdbc.update("UPDATE guardians SET last_name = 'Rao', phone = '98450 33333' WHERE id = ?", mother.guardianId()));
        as(() -> jdbc.update("UPDATE student_guardian SET relationship = 'MOTHER', is_primary = FALSE, is_emergency_contact = TRUE WHERE id = ?",
                mother.linkId()));
        as(() -> jdbc.update("UPDATE student_guardian SET relationship = 'FATHER', is_primary = TRUE WHERE id = ?", father.linkId()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("offered on the Design page, all off: the default details are the same four as always")
    void offeredOff() throws Exception {
        JsonNode view = json.readTree(send(get(DESIGN)).getContentAsString());
        List<String> offered = json.convertValue(view.get("choices").get("fields"), new tools.jackson.core.type.TypeReference<List<String>>() { });
        assertThat(offered).contains("DATE_OF_BIRTH", "ADMISSION_NUMBER", "GENDER", "STUDENT_PHONE", "FATHER_NAME",
                "MOTHER_NAME", "PARENT_PHONE", "EMERGENCY_CONTACT", "HOME_ADDRESS", "ACADEMIC_YEAR");
        assertThat(offered).noneMatch(f -> f.contains("AADHAAR") || f.contains("RELIGION"));
        assertThat(json.convertValue(view.get("fields"), new tools.jackson.core.type.TypeReference<List<String>>() { }))
                .containsExactly("CLASS_SECTION", "ROLL_NUMBER", "BLOOD_GROUP", "VALID_TILL");
    }

    @Test
    @DisplayName("chosen on a Modern design, a class prints them from the child's record and their parents'")
    void modernPrints() throws Exception {
        save("MODERN_UPRIGHT", "[\"CLASS_SECTION\",\"DATE_OF_BIRTH\",\"ADMISSION_NUMBER\",\"FATHER_NAME\",\"EMERGENCY_CONTACT\",\"ACADEMIC_YEAR\"]");
        String text = sectionText(null);
        String admission = as(() -> jdbc.queryForObject("SELECT admission_number FROM students WHERE id = ?", String.class, asha.id()));
        assertThat(text).contains("20-03-2014", admission, "Ramesh Rao", "Lakshmi Rao (Mother) 98450 33333");
        assertThat(text).as("not chosen, not printed").doesNotContain("98450 11111", "12 Lake Road", "98450 22222");
    }

    @Test
    @DisplayName("on Classic too, and in a saved style: the mother, the parent phone (the main contact's), gender and address")
    void classicAndStyle() throws Exception {
        save("CLASSIC", "[\"CLASS_SECTION\",\"MOTHER_NAME\",\"PARENT_PHONE\",\"GENDER\",\"HOME_ADDRESS\"]");
        assertThat(sectionText(null)).contains("Lakshmi Rao", "98450 22222", "Female", "12 Lake Road, Mysuru");

        MockHttpServletResponse made = send(post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON).content(
                "{\"kind\":\"STUDENT\",\"name\":\"Full\",\"options\":{\"details\":[\"STUDENT_PHONE\",\"FATHER_NAME\",\"ACADEMIC_YEAR\"]}}"));
        assertThat(made.getStatus()).as(made.getContentAsString()).isEqualTo(201);
        String id = json.readTree(made.getContentAsString()).get("id").asText();
        assertThat(sectionText("STYLE:" + id)).contains("98450 11111", "Ramesh Rao");
    }

    @Test
    @DisplayName("at most six details on a card, on the Design page and in a saved style; staff cards cannot show a child's")
    void limits() throws Exception {
        MockHttpServletResponse seven = send(put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(design("MODERN_UPRIGHT",
                "[\"CLASS_SECTION\",\"ROLL_NUMBER\",\"BLOOD_GROUP\",\"VALID_TILL\",\"DATE_OF_BIRTH\",\"GENDER\",\"ACADEMIC_YEAR\"]")));
        assertThat(seven.getStatus()).isEqualTo(422);
        assertThat(seven.getContentAsString()).contains("up to 6 details");
        assertThat(send(post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON).content("""
                {"kind":"STUDENT","name":"Too many","options":{"details":["CLASS_SECTION","ROLL_NUMBER","BLOOD_GROUP",
                 "VALID_TILL","DATE_OF_BIRTH","GENDER","ACADEMIC_YEAR"]}}""")).getStatus()).isEqualTo(422);
        assertThat(send(post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON).content(
                "{\"kind\":\"STAFF\",\"name\":\"Staff\",\"options\":{\"details\":[\"FATHER_NAME\"]}}")).getStatus()).isEqualTo(422);
    }

    @Test
    @DisplayName("a sample card (Try print, the editor's preview) shows made-up further details, never the real child's")
    void sampleIsMadeUp() throws Exception {
        MockHttpServletResponse made = send(post(DESIGN + "/styles").contentType(MediaType.APPLICATION_JSON).content(
                "{\"kind\":\"STUDENT\",\"name\":\"Sample\",\"options\":{\"details\":[\"DATE_OF_BIRTH\",\"PARENT_PHONE\",\"HOME_ADDRESS\"]}}"));
        String id = json.readTree(made.getContentAsString()).get("id").asText();
        MockHttpServletResponse sample = send(post(DESIGN + "/styles/" + id + "/try-print"));
        assertThat(sample.getStatus()).isEqualTo(200);
        try (PDDocument pdf = Loader.loadPDF(sample.getContentAsByteArray())) {
            String text = new PDFTextStripper().getText(pdf);
            assertThat(text).contains("15-08-2014", "98450 00001", "12 Lake Road, Mysuru");
            assertThat(text).doesNotContain("20-03-2014", "98450 22222");
        }
    }

    // =====================================================================

    private void save(String look, String fields) throws Exception {
        MockHttpServletResponse saved = send(put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(design(look, fields)));
        assertThat(saved.getStatus()).as(saved.getContentAsString()).isEqualTo(200);
    }

    private static String design(String look, String fields) {
        return """
                {"brandColour":"#0D2B54","logoPosition":"HEADER_RIGHT","fields":%s,"staffFields":["EMPLOYEE_ID"],
                 "look":"%s","staffLook":"CLASSIC"}""".formatted(fields, look);
    }

    private String sectionText(String look) throws Exception {
        MockHttpServletResponse cards = send(get("/api/v1/academics/sections/" + school.sectionA().id() + "/id-cards"
                + (look == null ? "" : "?look=" + look)));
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
