package com.schoolmanagement.people.staff;

import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.staff.dto.UpdateStaffStatusRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * A staff ID card after printing: its QR code, the verify page, the office
 * switching it off and on or issuing a new one, check-in with new and old
 * cards, and the card's secret code staying out of every answer and log.
 * Staff cards only: student cards carry no code.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Staff card QR code and verify page")
class StaffCardTest {

    @Autowired private StaffService staff;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;

    private int phones = 10;
    private Long schoolId;
    private String admin;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Card Check");
        admin = token(schoolId, "SCHOOL_ADMIN");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("the verify page: photo, name, designation and Valid, for every staff role; never parents or students")
    void valid() throws Exception {
        StaffDetail ravi = hire("Ravi");
        String link = link(ravi);

        for (String role : List.of("SCHOOL_ADMIN", "PRINCIPAL", "OFFICE_CLERK", "TEACHER", "ACCOUNTANT", "STAFF")) {
            MockHttpServletResponse response = check(link, token(schoolId, role));
            assertThat(response.getStatus()).as(role).isEqualTo(200);
            assertThat(response.getContentAsString()).as(role)
                    .contains("\"result\":\"VALID\"", "\"fullName\":\"Ravi Kumar\"", "\"designation\":\"Senior Teacher\"");
        }
        for (String role : List.of("PARENT", "STUDENT")) {
            // Refused either way: a student login with no child linked is turned away before the permission check.
            assertThat(check(link, token(schoolId, role)).getStatus()).as(role).isIn(401, 403);
        }
        // The code typed or scanned on its own, and the old printed card, read the same.
        assertThat(check(secret(ravi), admin).getContentAsString()).contains("\"result\":\"VALID\"");
        assertThat(check(secret(ravi).toUpperCase(Locale.ROOT), admin).getContentAsString()).contains("\"result\":\"VALID\"");
        assertThat(check("SMSTAFF1:" + secret(ravi), admin).getContentAsString()).contains("\"result\":\"VALID\"");
    }

    @Test
    @DisplayName("not valid, with the reason: switched off (when and why), left the school; unknown for a replaced card or another school's")
    void notValid() throws Exception {
        StaffDetail ravi = hire("Ravi");
        String link = link(ravi);

        MockHttpServletResponse off = act(admin, "/staff/" + ravi.id() + "/card/switch-off", "{\"reason\":\"Reported lost\"}");
        assertThat(off.getStatus()).isEqualTo(200);
        assertThat(off.getContentAsString()).contains("\"on\":false", "\"switchedOffReason\":\"Reported lost\"",
                "\"switchedOffByName\":\"Card Tester\"");
        String answer = check(link, admin).getContentAsString();
        assertThat(answer).contains("\"result\":\"NOT_VALID\"", "The office switched this card off on ", ": Reported lost");

        assertThat(act(admin, "/staff/" + ravi.id() + "/card/switch-on", "").getContentAsString()).contains("\"on\":true");
        assertThat(check(link, admin).getContentAsString()).contains("\"result\":\"VALID\"");

        in(schoolId, () -> staff.changeStatus(ravi.id(), new UpdateStaffStatusRequest(com.schoolmanagement.people.staff.StaffStatus.RESIGNED, "Moved")));
        assertThat(check(link, admin).getContentAsString())
                .contains("\"result\":\"NOT_VALID\"", "Ravi Kumar no longer works here.");

        StaffDetail meera = hire("Meera");
        String old = link(meera);
        assertThat(act(admin, "/staff/" + meera.id() + "/card/reissue", "").getStatus()).isEqualTo(200);
        String replaced = check(old, admin).getContentAsString();
        assertThat(replaced).contains("\"result\":\"UNKNOWN\"", "replaced by a new card").doesNotContain("Meera");
        assertThat(check(link(meera), admin).getContentAsString()).contains("\"result\":\"VALID\"");

        String elsewhere = check(link(meera), token(newSchool("Other"), "SCHOOL_ADMIN")).getContentAsString();
        assertThat(elsewhere).contains("\"result\":\"UNKNOWN\"").doesNotContain("Meera");
    }

    @Test
    @DisplayName("switching off, on and a new card: the office only, written to the audit log, and a new card is switched on")
    @SuppressWarnings("unchecked")
    void officeOnly() throws Exception {
        StaffDetail ravi = hire("Ravi");
        String teacher = token(schoolId, "TEACHER");
        assertThat(act(teacher, "/staff/" + ravi.id() + "/card/switch-off", "{}").getStatus()).isEqualTo(403);
        assertThat(act(teacher, "/staff/" + ravi.id() + "/card/reissue", "").getStatus()).isEqualTo(403);
        assertThat(call(get("/api/v1/staff/" + ravi.id() + "/card"), teacher).getStatus()).isEqualTo(403);

        act(admin, "/staff/" + ravi.id() + "/card/switch-off", "{}");
        MockHttpServletResponse again = act(admin, "/staff/" + ravi.id() + "/card/switch-off", "{}");
        assertThat(again.getStatus()).isEqualTo(422);
        assertThat(again.getContentAsString()).contains("Ravi Kumar's card is already switched off.");
        String before = secret(ravi);
        assertThat(act(admin, "/staff/" + ravi.id() + "/card/reissue", "").getContentAsString()).contains("\"on\":true");
        assertThat(secret(ravi)).isNotEqualTo(before);

        List<Object> actions = in(schoolId, () -> (List<Object>) entityManager.createNativeQuery(
                        "SELECT action FROM audit_log WHERE entity_id = :id ORDER BY id")
                .setParameter("id", ravi.id().toString()).getResultList());
        assertThat(actions).containsExactly(StaffCardService.CARD_SWITCHED_OFF, StaffCardService.CARD_REISSUED);
    }

    @Test
    @DisplayName("check-in: the new card works; a switched-off card cannot check in; old cards stop once the admin says so")
    void checkin() throws Exception {
        StaffDetail ravi = hire("Ravi");
        StaffDetail meera = hire("Meera");
        StaffDetail asha = hire("Asha");

        assertThat(scan(link(ravi))).contains("\"outcome\":\"MARKED\"");

        act(admin, "/staff/" + meera.id() + "/card/switch-off", "{\"reason\":\"Misused\"}");
        assertThat(scan(link(meera))).contains("\"outcome\":\"CARD_SWITCHED_OFF\"",
                "This card has been switched off by the office. Please see the office.");

        String settings = """
                {"lateAfter":"23:59","requireLocation":false,"radiusMeters":200,"requireNetwork":false,"newCardsOnly":%s}""";
        assertThat(call(put("/api/v1/staff-attendance/settings").contentType(MediaType.APPLICATION_JSON)
                .content(settings.formatted("true")), admin).getContentAsString()).contains("\"newCardsOnly\":true");
        assertThat(scan("SMSTAFF1:" + secret(asha))).contains("\"outcome\":\"OLD_CARD\"",
                "This is an old card. Please use your new ID card.");
        // Left out of the request, the setting stays as it is.
        call(put("/api/v1/staff-attendance/settings").contentType(MediaType.APPLICATION_JSON)
                .content(settings.replace(",\"newCardsOnly\":%s", "")), admin);
        assertThat(call(get("/api/v1/staff-attendance/settings"), admin).getContentAsString()).contains("\"newCardsOnly\":true");

        call(put("/api/v1/staff-attendance/settings").contentType(MediaType.APPLICATION_JSON)
                .content(settings.formatted("false")), admin);
        assertThat(scan("SMSTAFF1:" + secret(asha))).contains("\"outcome\":\"MARKED\"");
    }

    @Test
    @DisplayName("the card's secret code is in no answer, error message or log line")
    void secretStaysSecret(CapturedOutput output) throws Exception {
        StaffDetail ravi = hire("Ravi");
        String code = secret(ravi);
        String upper = code.toUpperCase(Locale.ROOT);
        String link = link(ravi);

        List<String> answers = List.of(
                check(link, admin).getContentAsString(),
                check(link, token(newSchool("Other"), "SCHOOL_ADMIN")).getContentAsString(),
                act(admin, "/staff/" + ravi.id() + "/card/switch-off", "{\"reason\":\"Lost\"}").getContentAsString(),
                check(link, admin).getContentAsString(),
                scan(link),
                act(admin, "/staff/" + ravi.id() + "/card/switch-on", "").getContentAsString(),
                call(get("/api/v1/staff/" + ravi.id() + "/card"), admin).getContentAsString(),
                act(admin, "/staff/" + ravi.id() + "/card/reissue", "").getContentAsString(),
                check(link, admin).getContentAsString(),
                check("x".repeat(301), admin).getContentAsString());
        for (String answer : answers) {
            assertThat(answer).doesNotContain(code).doesNotContain(upper);
        }
        assertThat(output.getAll()).doesNotContain(code).doesNotContain(upper);
    }

    // =====================================================================

    private StaffDetail hire(String first) {
        String phone = "+9190000001" + (phones++);
        StaffRequest request = new StaffRequest(first, "Kumar", Gender.MALE, phone, "Senior Teacher",
                StaffType.TEACHING, LocalDate.of(2020, 4, 1), null, null, null, null, null, null, null, null, null, null);
        return in(schoolId, () -> staff.hire(request));
    }

    /** What the printed card's QR code holds. */
    private String link(StaffDetail member) {
        return in(schoolId, () -> staff.card(member.id())).qrPayload();
    }

    private String secret(StaffDetail member) {
        String link = link(member);
        return link.substring(link.length() - 32).toLowerCase(Locale.ROOT);
    }

    private MockHttpServletResponse check(String code, String token) throws Exception {
        String body = "{\"code\":\"" + code + "\"}";
        return call(post("/api/v1/staff-cards/check").contentType(MediaType.APPLICATION_JSON).content(body), token);
    }

    private String scan(String code) throws Exception {
        return call(post("/api/v1/staff-attendance/scan").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\"}"), admin).getContentAsString();
    }

    private MockHttpServletResponse act(String token, String path, String body) throws Exception {
        var request = post("/api/v1" + path);
        if (!body.isEmpty()) {
            request = request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return call(request, token);
    }

    private MockHttpServletResponse call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                                         String token) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "CC" + u, "cc" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private String token(Long school, String roleCode) {
        User user = in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User u = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Card", "Tester");
            u.addRole(role);
            User saved = userRepository.save(u);
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(saved.getId());
            }
            return saved;
        });
        return jwt.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }
}
