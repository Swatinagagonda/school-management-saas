package com.schoolmanagement.iam.phone;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.people.student.dto.UpdateStudentStatusRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.portal.account.PortalAccountService;
import com.schoolmanagement.portal.account.dto.CreateParentAccountRequest;
import com.schoolmanagement.portal.account.dto.CreateStudentAccountRequest;
import com.schoolmanagement.portal.account.dto.PortalAccountView;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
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

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Signing in with a mobile number and a code (V38): parents and students
 * only, a code that works once for five minutes, limits per number, the same
 * answer for a number with no login, a choice when a number has several, and
 * logins the office makes with a phone number only. Over HTTP, as the
 * sign-in page uses it; in the test profile the code comes back in the answer.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Phone sign-in")
class PhoneSignInTest {

    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired private StudentService students;
    @Autowired private PortalAccountService portalAccounts;
    @Autowired private AcademicStructureService academics;
    @Autowired private SchoolClock clock;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private EntityManager entityManager;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private ObjectMapper json;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // ------------------------------------------------------------- signing in

    @Test
    @DisplayName("a parent with a phone-only login: no email, signs in with the code, typed any way")
    void phoneOnlyParent() throws Exception {
        World school = school("Phone");
        String mobile = mobile();
        StudentDetail asha = school.admit("Asha", spaced(mobile), null);

        PortalAccountView login = school.as(() ->
                portalAccounts.createParentAccount(asha.guardians().getFirst().id(), CreateParentAccountRequest.byPhone()));
        assertThat(login.email()).isNull();
        assertThat(login.phoneOnly()).isEqualTo("+91 ******" + mobile.substring(6));

        JsonNode sent = send("0" + mobile);
        assertThat(sent.get("message").asString()).isEqualTo(PhoneSignInService.SENT);
        JsonNode signedIn = verify("+91" + mobile, sent.get("testCode").asString());
        assertThat(signedIn.path("signedIn").path("user").path("roles").get(0).asString()).isEqualTo("PARENT");
        assertThat(signedIn.path("signedIn").path("user").path("firstName").asString()).isEqualTo("Lata");

        String token = signedIn.path("signedIn").path("accessToken").asString();
        assertThat(mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("a parent who has an email login can sign in by phone too")
    void emailLoginByPhone() throws Exception {
        World school = school("Email");
        String mobile = mobile();
        StudentDetail asha = school.admit("Asha", mobile, null);
        school.as(() -> portalAccounts.createParentAccount(asha.guardians().getFirst().id(),
                new CreateParentAccountRequest("lata+" + mobile + "@home.test", "Parent-Pass-2026", false)));

        assertThat(verify(mobile, send(mobile).get("testCode").asString()).path("signedIn").path("accessToken").asString())
                .isNotBlank();
    }

    @Test
    @DisplayName("a student with their own number signs in; once they have left, the number signs in to nothing")
    void student() throws Exception {
        World school = school("Pupil");
        String own = mobile();
        StudentDetail kiran = school.admit("Kiran", mobile(), own);
        school.as(() -> portalAccounts.createStudentAccount(kiran.id(), CreateStudentAccountRequest.byPhone()));

        assertThat(verify(own, send(own).get("testCode").asString())
                .path("signedIn").path("user").path("roles").get(0).asString()).isEqualTo("STUDENT");

        school.as(() -> students.changeStatus(kiran.id(), new UpdateStudentStatusRequest(StudentStatus.WITHDRAWN, "Left")));
        MockHttpServletResponse refused = verifyRaw(own, send(own).get("testCode").asString());
        assertThat(refused.getStatus()).isEqualTo(401);
        assertThat(refused.getContentAsString()).contains(PhoneSignInService.NO_LOGIN);
    }

    @Test
    @DisplayName("never staff: a teacher whose login is also a parent's signs in with email and password only")
    void notStaff() throws Exception {
        World school = school("Staff");
        String mobile = mobile();
        StudentDetail asha = school.admit("Asha", mobile, null);
        String teacherEmail = "teacher+" + mobile + "@school.test";
        school.user("TEACHER", teacherEmail);
        school.as(() -> portalAccounts.createParentAccount(asha.guardians().getFirst().id(),
                new CreateParentAccountRequest(teacherEmail, null, true)));

        MockHttpServletResponse refused = verifyRaw(mobile, send(mobile).get("testCode").asString());
        assertThat(refused.getStatus()).isEqualTo(401);
        assertThat(refused.getContentAsString()).contains(PhoneSignInService.NO_LOGIN);
    }

    // ------------------------------------------------------------ the code

    @Test
    @DisplayName("a code works once; only the newest works; five wrong tries use it up")
    void codeRules() throws Exception {
        World school = school("Code");
        String mobile = mobile();
        school.parentByPhone("Asha", mobile);

        String first = send(mobile).get("testCode").asString();
        String second = send(mobile).get("testCode").asString();
        assertThat(verifyRaw(mobile, first).getStatus()).as("an older code").isEqualTo(401);
        assertThat(verifyRaw(mobile, second).getStatus()).isEqualTo(200);
        assertThat(verifyRaw(mobile, second).getStatus()).as("used once already").isEqualTo(401);

        String mobile2 = mobile();
        school.parentByPhone("Tara", mobile2);
        String code = send(mobile2).get("testCode").asString();
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            MockHttpServletResponse attempt = verifyRaw(mobile2, wrong);
            assertThat(attempt.getStatus()).isEqualTo(401);
            assertThat(attempt.getContentAsString()).contains(PhoneSignInService.WRONG);
        }
        assertThat(verifyRaw(mobile2, code).getStatus()).as("worn out by five wrong tries").isEqualTo(401);
    }

    @Test
    @DisplayName("three codes a number in fifteen minutes; a number with no login gets the same answer and the same limit")
    void limitsAndNoEnumeration() throws Exception {
        World school = school("Limit");
        String known = mobile();
        school.parentByPhone("Asha", known);
        String unknown = mobile();

        for (String number : List.of(known, unknown)) {
            for (int i = 0; i < 3; i++) {
                MockHttpServletResponse ok = sendRaw(number);
                assertThat(ok.getStatus()).isEqualTo(200);
                assertThat(json.readTree(ok.getContentAsString()).get("message").asString()).isEqualTo(PhoneSignInService.SENT);
            }
            MockHttpServletResponse fourth = sendRaw(number);
            assertThat(fourth.getStatus()).as(number).isEqualTo(429);
            assertThat(fourth.getContentAsString()).contains("Too many codes for this number");
        }
    }

    @Test
    @DisplayName("not a mobile number: refused with what to type")
    void notAMobile() throws Exception {
        MockHttpServletResponse response = sendRaw("12345");
        assertThat(response.getStatus()).isEqualTo(422);
        assertThat(response.getContentAsString()).contains("Enter a 10-digit mobile number.");
        assertThat(mvc.perform(post("/api/v1/auth/phone/verify").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("phone", mobile(), "code", "12ab56"))))
                .andReturn().getResponse().getStatus()).isEqualTo(400);
    }

    // -------------------------------------------------------- several logins

    @Test
    @DisplayName("one number, logins at two schools: the code, then a choice of school; the choice works once")
    void choice() throws Exception {
        String mobile = mobile();
        World greenfield = school("Greenfield");
        World sunrise = school("Sunrise");
        greenfield.parentByPhone("Asha", mobile);
        sunrise.parentByPhone("Tara", mobile);

        JsonNode verified = verify(mobile, send(mobile).get("testCode").asString());
        assertThat(verified.path("signedIn").isMissingNode() || verified.path("signedIn").isNull()).isTrue();
        JsonNode choices = verified.get("choices");
        assertThat(choices).hasSize(2);
        assertThat(List.of(choices.get(0).get("schoolName").asString(), choices.get(1).get("schoolName").asString()))
                .containsExactlyInAnyOrder(greenfield.name, sunrise.name);
        JsonNode pick = choices.get(0).get("schoolName").asString().equals(sunrise.name) ? choices.get(0) : choices.get(1);
        assertThat(pick.get("kind").asString()).isEqualTo("Parent");
        String choiceToken = verified.get("choiceToken").asString();

        assertThat(choose(choiceToken, UUID.randomUUID().toString()).getStatus()).as("not one of them").isEqualTo(401);
        MockHttpServletResponse chosen = choose(choiceToken, pick.get("id").asString());
        assertThat(chosen.getStatus()).isEqualTo(200);
        assertThat(json.readTree(chosen.getContentAsString()).path("user").path("schoolName").asString()).isEqualTo(sunrise.name);
        assertThat(choose(choiceToken, pick.get("id").asString()).getStatus()).as("used once already").isEqualTo(401);
    }

    // ------------------------------------------------------ keeping in step

    @Test
    @DisplayName("the number follows the guardian: a changed phone signs in, the old one no longer does")
    void phoneChanges() throws Exception {
        World school = school("Change");
        String before = mobile();
        StudentDetail asha = school.parentByPhone("Asha", before);
        String after = mobile();
        school.as(() -> entityManager.createNativeQuery("UPDATE guardians SET phone = :phone WHERE uuid = :id")
                .setParameter("phone", after).setParameter("id", asha.guardians().getFirst().id()).executeUpdate());

        assertThat(verifyRaw(before, send(before).get("testCode").asString()).getContentAsString())
                .contains(PhoneSignInService.NO_LOGIN);
        assertThat(verifyRaw(after, send(after).get("testCode").asString()).getStatus()).isEqualTo(200);
    }

    // ------------------------------------------------- what the office sees

    @Test
    @DisplayName("the office: phone-only needs a mobile on file; such a login has no password to reset")
    void office() throws Exception {
        World school = school("Office");
        StudentDetail landline = school.admit("Asha", "080 2345 678", null);
        assertThatThrownBy(() -> school.as(() -> portalAccounts.createParentAccount(
                landline.guardians().getFirst().id(), CreateParentAccountRequest.byPhone())))
                .hasMessageContaining("Add a 10-digit mobile number for Lata Rao first");

        StudentDetail asha = school.parentByPhone("Tara", mobile());
        assertThatThrownBy(() -> school.as(() -> {
            portalAccounts.resetGuardianPassword(asha.guardians().getFirst().id(), "Temporary-Pass-2026");
            return null;
        })).hasMessageContaining("There is no password to reset");

        String admin = school.token("SCHOOL_ADMIN");
        String body = "{\"email\":\"someone@home.test\",\"phoneOnly\":true}";
        assertThat(mvc.perform(post("/api/v1/portal-accounts/guardians/" + landline.guardians().getFirst().id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus()).as("phone-only with an email").isEqualTo(400);
    }

    // =====================================================================

    /** A ten-digit Indian mobile no other test run will have used. */
    private static String mobile() {
        return "9" + String.format("%09d", RANDOM.nextInt(1_000_000_000));
    }

    private static String spaced(String mobile) {
        return "+91 " + mobile.substring(0, 5) + " " + mobile.substring(5);
    }

    private MockHttpServletResponse sendRaw(String phone) throws Exception {
        return mvc.perform(post("/api/v1/auth/phone/send-code").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("phone", phone)))).andReturn().getResponse();
    }

    private JsonNode send(String phone) throws Exception {
        MockHttpServletResponse response = sendRaw(phone);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json.readTree(response.getContentAsString());
    }

    private MockHttpServletResponse verifyRaw(String phone, String code) throws Exception {
        return mvc.perform(post("/api/v1/auth/phone/verify").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("phone", phone, "code", code)))).andReturn().getResponse();
    }

    private JsonNode verify(String phone, String code) throws Exception {
        MockHttpServletResponse response = verifyRaw(phone, code);
        assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
        return json.readTree(response.getContentAsString());
    }

    private MockHttpServletResponse choose(String token, String accountId) throws Exception {
        return mvc.perform(post("/api/v1/auth/phone/choose").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("choiceToken", token, "accountId", accountId))))
                .andReturn().getResponse();
    }

    private World school(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        String u = UUID.randomUUID().toString().substring(0, 8);
        String name = prefix + " School " + u;
        Long id = transactionTemplate.execute(status ->
                schoolRepository.save(new School(name, "PS" + u, "ps" + u, premium)).getId());
        World world = new World(id, name);
        world.setUp();
        return world;
    }

    /** One school, with Grade 5 A this session, run as its administrator. */
    private final class World {
        final Long id;
        final String name;
        LocalDate today;
        SectionResponse fiveA;
        UserPrincipal admin;

        World(Long id, String name) {
            this.id = id;
            this.name = name;
        }

        void setUp() {
            today = in(() -> clock.today());
            LocalDate start = today.minusMonths(6).withDayOfMonth(1);
            in(() -> sessionRepository.save(new AcademicSession("Current", start, start.plusYears(1).minusDays(1), true)));
            ClassResponse grade5 = in(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
            fiveA = in(() -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
            User user = user("SCHOOL_ADMIN", "admin+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test");
            admin = UserPrincipal.from(in(() -> userRepository.findByIdWithRolesAndPermissions(user.getId()).orElseThrow()));
        }

        /** Admits a child of Lata Rao (on that phone); the child's own phone is optional. */
        StudentDetail admit(String first, String motherPhone, String ownPhone) {
            return as(() -> students.admit(new StudentRequest(first, "Rao", LocalDate.of(2012, 6, 15), Gender.FEMALE,
                    today, null, null, null, null, null, ownPhone, null, null, null,
                    List.of(new GuardianRequest("Lata", "Rao", motherPhone, null, null, null, null,
                            Relationship.MOTHER, true, true, true, null)),
                    fiveA.id(), null)));
        }

        /** A child whose mother has a phone-only login on that number. */
        StudentDetail parentByPhone(String first, String mobile) {
            StudentDetail child = admit(first, mobile, null);
            as(() -> portalAccounts.createParentAccount(child.guardians().getFirst().id(), CreateParentAccountRequest.byPhone()));
            return child;
        }

        <T> T in(Supplier<T> action) {
            return TenantContext.runAs(id, () -> transactionTemplate.execute(s -> action.get()));
        }

        /** As the school's administrator, as an office request would be. */
        <T> T as(Supplier<T> action) {
            return in(() -> {
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
                try {
                    return action.get();
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
        }

        User user(String roleCode, String email) {
            return in(() -> {
                var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
                User user = new User(id, email, passwordEncoder.encode("IrrelevantPass12345"), "Test", roleCode);
                user.addRole(role);
                return userRepository.save(user);
            });
        }

        String token(String roleCode) {
            User user = user(roleCode, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test");
            return jwt.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        }
    }
}
