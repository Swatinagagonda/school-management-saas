package com.schoolmanagement.people.admission;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.admission.dto.AdmissionFormPrint;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * STEP 2B-d: the printed admission form.
 *
 * <p>Grade 5 A in the current session ("2026-27"), signed in as a school admin.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Admission form")
class AdmissionFormTest {

    @Autowired private AdmissionFormService forms;
    @Autowired private StudentService students;
    @Autowired private AcademicStructureService academics;
    @Autowired private SchoolClock clock;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;

    private Long schoolId;
    private String schoolName;
    private LocalDate today;
    private SectionResponse fiveA;

    @BeforeEach
    void setUp() {
        schoolName = "Form School " + UUID.randomUUID().toString().substring(0, 8);
        schoolId = newSchool(schoolName);
        signInAs(schoolId, "SCHOOL_ADMIN");
        today = in(schoolId, () -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        in(schoolId, () -> sessionRepository.save(new AcademicSession("2026-27", start, start.plusYears(1).minusDays(1), true)));
        ClassResponse grade5 = in(schoolId, () -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        fiveA = in(schoolId, () -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("the school's header, the student as admitted, the class, section and roll this session, and both parents")
    void placed() {
        StudentDetail meera = admit(fiveA.id(), "7");

        AdmissionFormPrint form = in(schoolId, () -> forms.print(meera.id()));

        assertThat(form.letterhead().name()).isEqualTo(schoolName);
        assertThat(form.student().admissionNumber()).isEqualTo(meera.admissionNumber());
        assertThat(form.student().fullName()).isEqualTo("Meera Iyer");
        assertThat(form.student().previousSchool()).isEqualTo("Little Flower Nursery");
        assertThat(form.student().guardians()).extracting(g -> g.fullName(), g -> g.relationship(), g -> g.primary())
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("Lata Iyer", Relationship.MOTHER, true),
                        org.assertj.core.groups.Tuple.tuple("Ravi Iyer", Relationship.FATHER, false));
        assertThat(form.className()).isEqualTo("Grade 5");
        assertThat(form.sectionName()).isEqualTo("A");
        assertThat(form.rollNumber()).isEqualTo("7");
        assertThat(form.sessionName()).isEqualTo("2026-27");
        assertThat(form.printedOn()).isEqualTo(today);
    }

    @Test
    @DisplayName("a student not yet placed prints with no class, rather than failing")
    void notPlaced() {
        StudentDetail meera = admit(null, null);

        AdmissionFormPrint form = in(schoolId, () -> forms.print(meera.id()));

        assertThat(form.student().fullName()).isEqualTo("Meera Iyer");
        assertThat(form.className()).isNull();
        assertThat(form.sectionName()).isNull();
        assertThat(form.sessionName()).isNull();
    }

    @Test
    @DisplayName("over HTTP: whoever reads students prints it; another school gets 404; nobody signed in gets 401")
    void access() throws Exception {
        StudentDetail meera = admit(fiveA.id(), null);
        String path = "/api/v1/students/" + meera.id() + "/admission-form";

        var ok = mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token(schoolId, "OFFICE_CLERK")))
                .andReturn().getResponse();
        assertThat(ok.getStatus()).isEqualTo(200);
        assertThat(ok.getContentAsString()).contains("\"admissionNumber\":\"" + meera.admissionNumber() + "\"")
                .contains("\"className\":\"Grade 5\"");

        Long other = newSchool("Other " + UUID.randomUUID().toString().substring(0, 8));
        assertThat(mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token(other, "SCHOOL_ADMIN")))
                .andReturn().getResponse().getStatus()).isEqualTo(404);
        assertThat(mvc.perform(get(path)).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    // -------------------------------------------------------------- helpers

    private StudentDetail admit(UUID sectionId, String roll) {
        return in(schoolId, () -> students.admit(new StudentRequest(
                "Meera", "Iyer", LocalDate.of(2015, 6, 15), Gender.FEMALE, today, null, "B+", "Indian", null,
                "Little Flower Nursery", null, null, "12 MG Road", "Bengaluru",
                List.of(new GuardianRequest("Lata", "Iyer", "+919845011111", null, null, "Teacher", null,
                                Relationship.MOTHER, true, true, true, null),
                        new GuardianRequest("Ravi", "Iyer", "+919845022222", null, null, "Engineer", null,
                                Relationship.FATHER, false, false, true, null)),
                sectionId, roll)));
    }

    private Long newSchool(String name) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(name, "AF" + u, "af" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private void signInAs(Long school, String roleCode) {
        Long userId = newUser(school, roleCode);
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private String token(Long school, String roleCode) {
        User user = in(school, () -> userRepository.findById(newUser(school, roleCode)).orElseThrow());
        return jwt.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private Long newUser(Long school, String roleCode) {
        return in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Form", "Office");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
    }
}
