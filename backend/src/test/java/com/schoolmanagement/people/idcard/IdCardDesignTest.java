package com.schoolmanagement.people.idcard;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.storage.TestImages;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolAdminService;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.dto.UpdateSchoolRequest;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Each school's own ID card design over HTTP, as the design page uses it:
 * the default, saving, the rules, Reset, who changed it (on the page and in
 * the audit log), the preview, the logo check, who may, and the separation
 * of schools.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ID card design")
class IdCardDesignTest {

    private static final String DESIGN = "/api/v1/settings/id-card-design";
    private static final List<String> ALL = List.of("CLASS_SECTION", "ROLL_NUMBER", "BLOOD_GROUP", "VALID_TILL");

    @Autowired private StudentService students;
    @Autowired private SchoolAdminService schoolAdmin;
    @Autowired private AcademicStructureService academics;
    @Autowired private SchoolClock clock;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private ObjectMapper json;

    private Long schoolId;
    private SectionResponse fiveA;
    private User adminUser;
    private String admin;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Design");
        LocalDate today = in(schoolId, () -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        in(schoolId, () -> sessionRepository.save(new AcademicSession("2026-27", start, start.plusYears(1).minusDays(1), true)));
        ClassResponse grade5 = in(schoolId, () -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        fiveA = in(schoolId, () -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
        adminUser = login(schoolId, "SCHOOL_ADMIN", "Swati", "Office");
        admin = tokenFor(adminUser);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("never changed: Classic navy, logo top right, every detail; the eight colours; no logo yet")
    void byDefault() throws Exception {
        JsonNode view = read(call(get(DESIGN), admin));
        assertThat(view.get("brandColour").asString()).isEqualTo("#0D2B54");
        assertThat(view.get("logoPosition").asString()).isEqualTo("HEADER_RIGHT");
        assertThat(view.get("fields").toString()).isEqualTo("[\"CLASS_SECTION\",\"ROLL_NUMBER\",\"BLOOD_GROUP\",\"VALID_TILL\"]");
        assertThat(view.get("isDefault").asBoolean()).isTrue();
        assertThat(view.path("changedByName").isMissingNode() || view.path("changedByName").isNull()).isTrue();
        assertThat(view.get("choices").get("colours")).hasSize(8);
        assertThat(view.get("logo").asString()).isEqualTo("MISSING");
    }

    @Test
    @DisplayName("saved: the cards print in it, the page says who and when, and the audit log has it")
    void save() throws Exception {
        StudentDetail asha = admit("Asha", "Rao");
        JsonNode saved = read(call(put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("brandColour", "#7A1F2B", "logoPosition", "HEADER_LEFT", "fields", List.of("ROLL_NUMBER", "CLASS_SECTION")))), admin));
        assertThat(saved.get("brandColour").asString()).isEqualTo("#7A1F2B");
        assertThat(saved.get("isDefault").asBoolean()).isFalse();
        assertThat(saved.get("changedByName").asString()).isEqualTo("Swati Office");
        assertThat(saved.get("changedAt").asString()).isNotBlank();

        // The card itself: the band in maroon.
        BufferedImage card = image(call(get("/api/v1/students/" + asha.id() + "/id-card/preview"), admin));
        assertThat(new Color(card.getRGB(10, 8))).isEqualTo(new Color(0x7A, 0x1F, 0x2B));
        String text = IdCardPdfTest.text(call(get("/api/v1/students/" + asha.id() + "/id-card"), admin).getContentAsByteArray());
        assertThat(text).contains("ROLL NO").doesNotContain("BLOOD GROUP", "VALID TILL");
        assertThat(text.indexOf("ROLL NO")).isLessThan(text.indexOf("CLASS & SEC"));

        List<?> audit = in(schoolId, () -> entityManager.createNativeQuery(
                "SELECT action, user_id, new_value->>'brandColour', old_value->>'brandColour' FROM audit_log WHERE action = :a")
                .setParameter("a", IdCardDesignService.DESIGN_CHANGED).getResultList());
        assertThat(audit).hasSize(1);
        Object[] row = (Object[]) audit.getFirst();
        assertThat(((Number) row[1]).longValue()).isEqualTo(adminUser.getId());
        assertThat(row[2]).isEqualTo("#7A1F2B");
        assertThat(row[3]).isEqualTo("#0D2B54");
    }

    @Test
    @DisplayName("refused with the reason: too light a colour, no detail, a detail a card may not show")
    void refused() throws Exception {
        for (var body : List.of(
                Map.of("brandColour", "#FFEB3B", "logoPosition", "HEADER_RIGHT", "fields", ALL),
                Map.of("brandColour", "#0D2B54", "logoPosition", "HEADER_RIGHT", "fields", List.of()),
                // Admission number became a choice (owner, 2026-12-06); Aadhaar never is.
                Map.of("brandColour", "#0D2B54", "logoPosition", "HEADER_RIGHT", "fields", List.of("AADHAAR")))) {
            MockHttpServletResponse response = call(put(DESIGN).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(body)), admin);
            assertThat(response.getStatus()).as(body.toString()).isEqualTo(422);
        }
        assertThat(read(call(get(DESIGN), admin)).get("isDefault").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("Reset to default: back to Classic navy in one step, and still recorded with who did it")
    void reset() throws Exception {
        call(put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("brandColour", "#1E6B3A", "logoPosition", "HEADER_LEFT", "fields", List.of("VALID_TILL")))), admin);
        JsonNode reset = read(call(post(DESIGN + "/reset"), admin));
        assertThat(reset.get("brandColour").asString()).isEqualTo("#0D2B54");
        assertThat(reset.get("logoPosition").asString()).isEqualTo("HEADER_RIGHT");
        assertThat(reset.get("fields")).hasSize(4);
        assertThat(reset.get("isDefault").asBoolean()).isTrue();
        assertThat(reset.get("changedByName").asString()).isEqualTo("Swati Office");
        Number resets = (Number) in(schoolId, () -> entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM audit_log WHERE action = :a").setParameter("a", IdCardDesignService.DESIGN_RESET).getSingleResult());
        assertThat(resets.intValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("the School profile form saves without touching the card design")
    void profileKeepsDesign() throws Exception {
        call(put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("brandColour", "#5B21B6", "logoPosition", "HEADER_RIGHT", "fields", ALL))), admin);
        // With a settings block: the form replaces the whole settings document.
        as(() -> schoolAdmin.updateCurrentSchool(new UpdateSchoolRequest("Renamed", null, null, null, null, null,
                "Asia/Kolkata", "INR", "en-IN", new com.schoolmanagement.platform.school.dto.SchoolSettingsDto(
                        java.util.Set.of(java.time.DayOfWeek.MONDAY), java.time.DayOfWeek.MONDAY, "dd/MM/yyyy", "ADM"))));
        assertThat(read(call(get(DESIGN), admin)).get("brandColour").asString()).isEqualTo("#5B21B6");
    }

    @Test
    @DisplayName("preview before saving: on a chosen student, on one picked when none is chosen, and on no student at all")
    void preview() throws Exception {
        String design = json.writeValueAsString(Map.of("brandColour", "#0F5E63", "logoPosition", "HEADER_LEFT", "fields", ALL));
        MockHttpServletResponse sample = call(post(DESIGN + "/preview").contentType(MediaType.APPLICATION_JSON).content(design), admin);
        assertThat(sample.getStatus()).as("no students yet: a made-up one").isEqualTo(200);
        assertThat(new Color(image(sample).getRGB(10, 8))).isEqualTo(new Color(0x0F, 0x5E, 0x63));

        StudentDetail longName = admit("Venkata Subrahmanya", "Lakshminarasimha Chakravarthy");
        String withStudent = json.writeValueAsString(Map.of("brandColour", "#0F5E63", "logoPosition", "HEADER_LEFT",
                "fields", ALL, "studentId", longName.id().toString()));
        assertThat(call(post(DESIGN + "/preview").contentType(MediaType.APPLICATION_JSON).content(withStudent), admin)
                .getContentType()).isEqualTo("image/png");
        // Not saved by previewing.
        assertThat(read(call(get(DESIGN), admin)).get("isDefault").asBoolean()).isTrue();

        String tooLight = json.writeValueAsString(Map.of("brandColour", "#FFFFFF", "logoPosition", "HEADER_LEFT", "fields", ALL));
        assertThat(call(post(DESIGN + "/preview").contentType(MediaType.APPLICATION_JSON).content(tooLight), admin)
                .getStatus()).isEqualTo(422);
    }

    @Test
    @DisplayName("the logo check: missing, too small to print sharp, fine; the ID card preview says so too")
    void logoCheck() throws Exception {
        StudentDetail asha = admit("Asha", "Rao");
        assertThat(call(get("/api/v1/students/" + asha.id() + "/id-card/preview"), admin).getHeader("X-Logo-Check")).isEqualTo("MISSING");
        as(() -> schoolAdmin.uploadLogo(TestImages.png(120, 90)));
        assertThat(read(call(get(DESIGN), admin)).get("logo").asString()).isEqualTo("LOW_QUALITY");
        assertThat(call(get("/api/v1/students/" + asha.id() + "/id-card/preview"), admin).getHeader("X-Logo-Check")).isEqualTo("LOW_QUALITY");
        as(() -> schoolAdmin.uploadLogo(TestImages.png(400, 400)));
        assertThat(read(call(get(DESIGN), admin)).get("logo").asString()).isEqualTo("OK");
    }

    @Test
    @DisplayName("only whoever configures the school; another school neither sees nor changes this one's design")
    void whoMay() throws Exception {
        // The principal has every feature since V77 (owner, 2026-12-06); these roles still do not design cards.
        for (String role : List.of("OFFICE_CLERK", "TEACHER", "ACCOUNTANT")) {
            String t = tokenFor(login(schoolId, role, "Test", role));
            assertThat(call(get(DESIGN), t).getStatus()).as(role).isEqualTo(403);
            assertThat(call(post(DESIGN + "/reset"), t).getStatus()).as(role).isEqualTo(403);
        }
        call(put(DESIGN).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("brandColour", "#6B3E1F", "logoPosition", "HEADER_RIGHT", "fields", ALL))), admin);

        Long other = newSchool("Other");
        String otherAdmin = tokenFor(login(other, "SCHOOL_ADMIN", "Other", "Admin"));
        assertThat(read(call(get(DESIGN), otherAdmin)).get("isDefault").asBoolean()).isTrue();
        StudentDetail asha = admit("Asha", "Rao");
        String onTheirChild = json.writeValueAsString(Map.of("brandColour", "#0D2B54", "logoPosition", "HEADER_RIGHT",
                "fields", ALL, "studentId", asha.id().toString()));
        assertThat(call(post(DESIGN + "/preview").contentType(MediaType.APPLICATION_JSON).content(onTheirChild), otherAdmin)
                .getStatus()).isEqualTo(404);
        assertThat(read(call(get(DESIGN), admin)).get("brandColour").asString()).isEqualTo("#6B3E1F");
    }

    // =====================================================================

    private StudentDetail admit(String first, String last) {
        return as(() -> students.admit(new StudentRequest(first, last, LocalDate.of(2015, 6, 15), Gender.FEMALE,
                in(schoolId, () -> clock.today()), null, "B+", null, null, null, null, null, null, null,
                List.of(new GuardianRequest("Lata", last, "98450 11111", null, null, null, null,
                        Relationship.MOTHER, true, true, true, null)),
                fiveA.id(), "7")));
    }

    private MockHttpServletResponse call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                                         String token) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }

    private JsonNode read(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json.readTree(response.getContentAsString());
    }

    private static BufferedImage image(MockHttpServletResponse response) throws Exception {
        assertThat(response.getStatus()).isEqualTo(200);
        return ImageIO.read(new ByteArrayInputStream(response.getContentAsByteArray()));
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "DS" + u, "ds" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    /** As this school's administrator, as an office request would be. */
    private <T> T as(Supplier<T> action) {
        UserPrincipal principal = UserPrincipal.from(in(schoolId, () ->
                userRepository.findByIdWithRolesAndPermissions(adminUser.getId()).orElseThrow()));
        return in(schoolId, () -> {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
            try {
                return action.get();
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    private User login(Long school, String roleCode, String first, String last) {
        return in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), first, last);
            user.addRole(role);
            User saved = userRepository.save(user);
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(saved.getId());
            }
            return saved;
        });
    }

    private String tokenFor(User user) {
        return jwt.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }
}
