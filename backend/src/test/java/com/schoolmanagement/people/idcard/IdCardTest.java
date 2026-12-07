package com.schoolmanagement.people.idcard;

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
import org.springframework.mock.web.MockHttpServletResponse;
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
 * Student ID cards over HTTP, as a browser asks for them: one child's card,
 * a whole section's, who may download which, what a card must never print,
 * and the separation of schools.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Student ID cards")
class IdCardTest {

    private static final LocalDate BORN = LocalDate.of(2015, 6, 15);

    @Autowired private StudentService students;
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
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private EntityManager entityManager;

    private Long schoolId;
    private LocalDate today;
    private LocalDate sessionEnd;
    private SectionResponse fiveA;
    private SectionResponse sixB;
    private String admin;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Cards");
        in(schoolId, () -> {
            School school = schoolRepository.findById(schoolId).orElseThrow();
            school.setAddress("12 MG Road");
            school.setCity("Mysuru");
            school.setPhone("0821 245 6789");
            return schoolRepository.save(school);
        });
        today = in(schoolId, () -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        sessionEnd = start.plusYears(1).minusDays(1);
        in(schoolId, () -> sessionRepository.save(new AcademicSession("Current", start, sessionEnd, true)));
        ClassResponse grade5 = in(schoolId, () -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        ClassResponse grade6 = in(schoolId, () -> academics.createClass(new ClassRequest("Grade 6", 6, null)));
        fiveA = in(schoolId, () -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
        sixB = in(schoolId, () -> academics.createSection(grade6.id(), new SectionRequest("B", 40, null)));
        admin = token(schoolId, "SCHOOL_ADMIN");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("one child's card: a PDF to save, with the school, name, class, roll number, blood group and validity")
    void oneCard() throws Exception {
        StudentDetail asha = admit("Asha", "Rao", "7", "B+", fiveA);

        MockHttpServletResponse response = call("/students/" + asha.id() + "/id-card", admin);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).isEqualTo("application/pdf");
        assertThat(response.getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment").contains("id-card-" + asha.admissionNumber() + ".pdf");
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");

        byte[] pdf = response.getContentAsByteArray();
        assertThat(IdCardPdfTest.pageCount(pdf)).isEqualTo(1);
        // The session reads upwards: the PDF reader returns it in pieces, so it is looked for whole.
        assertThat(IdCardPdfTest.text(pdf).replace(System.lineSeparator(), "")).contains("Current");
        // Student cards carry no code (owner, 2026-10-31).
        assertThat(IdCardPdfTest.qr(pdf)).isEmpty();
        assertThat(IdCardPdfTest.text(pdf)).contains("CARDS ", "12 MG Road, Mysuru", "Ph: 0821 245 6789",
                "IDENTITY CARD", "Asha Rao", "CLASS & SEC", "Grade 5 – A", "ROLL NO", "7", "BLOOD GROUP", "B+",
                "VALID TILL", day(sessionEnd), "Principal");
    }

    @Test
    @DisplayName("a card never prints the date of birth, the admission number, or the parent's name and phone")
    void nothingPrivate() throws Exception {
        StudentDetail asha = admit("Asha", "Rao", "7", "B+", fiveA);
        String text = IdCardPdfTest.text(call("/students/" + asha.id() + "/id-card", admin).getContentAsByteArray());

        assertThat(text).doesNotContain(asha.admissionNumber())
                .doesNotContain(day(BORN), BORN.toString())
                .doesNotContain("Lata", "98450", "11111");
        String section = IdCardPdfTest.text(call("/academics/sections/" + fiveA.id() + "/id-cards", admin)
                .getContentAsByteArray());
        assertThat(section).doesNotContain(asha.admissionNumber()).doesNotContain("Lata", "98450");
    }

    @Test
    @DisplayName("a section's cards: everyone studying there, ten to a page; not those who left, nor another section")
    void wholeSection() throws Exception {
        for (int i = 1; i <= 11; i++) {
            admit("Child" + i, "Rao", String.valueOf(i), null, fiveA);
        }
        StudentDetail left = admit("Gone", "Away", "12", null, fiveA);
        in(schoolId, () -> students.changeStatus(left.id(), new UpdateStudentStatusRequest(StudentStatus.WITHDRAWN, "Moved")));
        admit("Other", "Section", "1", null, sixB);

        MockHttpServletResponse response = call("/academics/sections/" + fiveA.id() + "/id-cards", admin);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("id-cards-Grade-5-A.pdf");
        byte[] pdf = response.getContentAsByteArray();
        assertThat(IdCardPdfTest.pageCount(pdf)).isEqualTo(2);
        assertThat(IdCardPdfTest.text(pdf)).contains("Child1 Rao", "Child10 Rao", "Child11 Rao")
                .doesNotContain("Gone Away", "Other Section");
    }

    @Test
    @DisplayName("Valid for (2026-12-03): this session, 1 year or 2 years changes only the Valid till date; anything else is refused")
    void validFor() throws Exception {
        admit("Asha", "Rao", "7", "B+", fiveA);
        String path = "/academics/sections/" + fiveA.id() + "/id-cards";
        assertThat(IdCardPdfTest.text(call(path, admin).getContentAsByteArray())).as("the session, as before")
                .contains("VALID TILL", day(sessionEnd), "Asha Rao");
        assertThat(IdCardPdfTest.text(call(path + "?validFor=SESSION", admin).getContentAsByteArray())).contains(day(sessionEnd));
        String oneYear = IdCardPdfTest.text(call(path + "?validFor=ONE_YEAR", admin).getContentAsByteArray());
        assertThat(oneYear).contains(day(today.plusYears(1)), "Asha Rao", "ROLL NO").doesNotContain(day(sessionEnd));
        assertThat(IdCardPdfTest.text(call(path + "?validFor=TWO_YEARS", admin).getContentAsByteArray()))
                .contains(day(today.plusYears(2)));
        assertThat(call(path + "?validFor=FOREVER", admin).getStatus()).isEqualTo(422);
        // The same for the preview, and for staff cards' path (the date itself is shared).
        assertThat(call("/academics/sections/" + fiveA.id() + "/id-cards/preview?validFor=ONE_YEAR", admin).getStatus())
                .isEqualTo(200);
    }

    @Test
    @DisplayName("refused, with the reason: a child who has left, and a section with nobody studying in it")
    void refused() throws Exception {
        StudentDetail left = admit("Gone", "Away", "1", null, fiveA);
        in(schoolId, () -> students.changeStatus(left.id(), new UpdateStudentStatusRequest(StudentStatus.WITHDRAWN, "Moved")));

        MockHttpServletResponse one = call("/students/" + left.id() + "/id-card", admin);
        assertThat(one.getStatus()).isEqualTo(422);
        assertThat(one.getContentAsString()).contains("Only a student who is studying here gets an ID card. Gone Away has left the school.");

        MockHttpServletResponse empty = call("/academics/sections/" + sixB.id() + "/id-cards", admin);
        assertThat(empty.getStatus()).isEqualTo(422);
        assertThat(empty.getContentAsString()).contains("No students are studying in Grade 6 B this session.");
    }

    @Test
    @DisplayName("one card for anyone who sees students; a whole section only for the admin, clerk and principal; never the portal")
    void whoMay() throws Exception {
        StudentDetail asha = admit("Asha", "Rao", "7", null, fiveA);
        String one = "/students/" + asha.id() + "/id-card";
        String section = "/academics/sections/" + fiveA.id() + "/id-cards";

        for (String role : List.of("SCHOOL_ADMIN", "OFFICE_CLERK", "PRINCIPAL")) {
            String t = token(schoolId, role);
            assertThat(call(one, t).getStatus()).as(role + " one card").isEqualTo(200);
            assertThat(call(section, t).getStatus()).as(role + " section").isEqualTo(200);
        }
        String teacher = token(schoolId, "TEACHER");
        assertThat(call(one, teacher).getStatus()).as("teacher one card").isEqualTo(200);
        assertThat(call(section, teacher).getStatus()).as("teacher section").isEqualTo(403);
        String accountant = token(schoolId, "ACCOUNTANT");
        assertThat(call(section, accountant).getStatus()).as("accountant section").isEqualTo(403);
        // The child's own student login, and a parent login: the portal has no ID cards yet.
        String own = studentLogin(asha);
        assertThat(call(one, own).getStatus()).as("the child's own login, one card").isEqualTo(403);
        assertThat(call(section, own).getStatus()).as("the child's own login, section").isEqualTo(403);
        String parent = token(schoolId, "PARENT");
        assertThat(call(one, parent).getStatus()).as("parent one card").isEqualTo(403);
        assertThat(call(section, parent).getStatus()).as("parent section").isEqualTo(403);
    }

    @Test
    @DisplayName("the principal's signature the office uploads prints on every card; only the office can fetch it")
    void signature() throws Exception {
        StudentDetail asha = admit("Asha", "Rao", "7", null, fiveA);
        var file = new org.springframework.mock.web.MockMultipartFile("file", "signature.png", "image/png",
                IdCardPdfTest.png(java.awt.Color.BLUE));
        assertThat(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/v1/settings/school/signature").file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        byte[] pdf = call("/students/" + asha.id() + "/id-card", admin).getContentAsByteArray();
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            // No photo and no logo here: the one picture is the signature.
            assertThat(document.getPage(0).getResources().getXObjectNames()).hasSize(1);
        }

        assertThat(call("/settings/school/signature", admin).getStatus()).isEqualTo(200);
        assertThat(call("/settings/school/signature", token(schoolId, "TEACHER")).getStatus()).isEqualTo(403);
        // The principal reads the school profile since V77 (owner, 2026-12-06).
        assertThat(call("/settings/school/signature", token(schoolId, "PRINCIPAL")).getStatus()).isNotEqualTo(403);
    }

    @Test
    @DisplayName("previews: one child's card alone, standing up; a section's first page with its totals")
    void previews() throws Exception {
        StudentDetail asha = admit("Asha", "Rao", "1", "B+", fiveA);
        for (int i = 2; i <= 10; i++) {
            admit("Child" + i, "Rao", String.valueOf(i), null, fiveA);
        }

        MockHttpServletResponse one = call("/students/" + asha.id() + "/id-card/preview", admin);
        assertThat(one.getStatus()).isEqualTo(200);
        assertThat(one.getContentType()).isEqualTo("image/png");
        assertThat(one.getHeader("X-Cards")).isEqualTo("1");
        assertThat(one.getHeader("X-Pages")).isEqualTo("1");
        var card = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(one.getContentAsByteArray()));
        // One card, standing: 54 x 85.6 mm at the preview's resolution.
        assertThat(card.getHeight()).isGreaterThan(card.getWidth());
        assertThat((double) card.getHeight() / card.getWidth()).isBetween(1.55, 1.62);

        MockHttpServletResponse section = call("/academics/sections/" + fiveA.id() + "/id-cards/preview", admin);
        assertThat(section.getStatus()).isEqualTo(200);
        assertThat(section.getHeader("X-Cards")).isEqualTo("10");
        assertThat(section.getHeader("X-Pages")).isEqualTo("2");
        var page = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(section.getContentAsByteArray()));
        // A whole A4 page.
        assertThat((double) page.getHeight() / page.getWidth()).isBetween(1.40, 1.43);

        String teacher = token(schoolId, "TEACHER");
        assertThat(call("/students/" + asha.id() + "/id-card/preview", teacher).getStatus()).isEqualTo(200);
        assertThat(call("/academics/sections/" + fiveA.id() + "/id-cards/preview", teacher).getStatus()).isEqualTo(403);
        String other = token(newSchool("Other"), "SCHOOL_ADMIN");
        assertThat(call("/students/" + asha.id() + "/id-card/preview", other).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("another school gets 404 for this school's child and section")
    void otherSchool() throws Exception {
        StudentDetail asha = admit("Asha", "Rao", "7", null, fiveA);
        String other = token(newSchool("Other"), "SCHOOL_ADMIN");
        assertThat(call("/students/" + asha.id() + "/id-card", other).getStatus()).isEqualTo(404);
        assertThat(call("/academics/sections/" + fiveA.id() + "/id-cards", other).getStatus()).isEqualTo(404);
        assertThat(call("/students/" + UUID.randomUUID() + "/id-card", admin).getStatus()).isEqualTo(404);
    }

    // =====================================================================

    private StudentDetail admit(String first, String last, String roll, String bloodGroup, SectionResponse section) {
        StudentRequest request = new StudentRequest(first, last, BORN, Gender.FEMALE, today, null, bloodGroup,
                null, null, null, null, null, null, null,
                List.of(new GuardianRequest("Lata", last, "98450 11111", null, null, null, null,
                        Relationship.MOTHER, true, true, true, null)),
                section.id(), roll);
        return in(schoolId, () -> students.admit(request));
    }

    private MockHttpServletResponse call(String path, String token) throws Exception {
        return mvc.perform(get("/api/v1" + path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse();
    }

    private static String day(LocalDate date) {
        return String.format("%02d-%02d-%d", date.getDayOfMonth(), date.getMonthValue(), date.getYear());
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "IC" + u, "ic" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    /** A STUDENT login linked from the child's record, as the portal makes one. */
    private String studentLogin(StudentDetail child) {
        User user = login(schoolId, "STUDENT");
        in(schoolId, () -> entityManager.createNativeQuery("UPDATE students SET user_id = :user WHERE uuid = :id")
                .setParameter("user", user.getId()).setParameter("id", child.id()).executeUpdate());
        return jwt.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private String token(Long school, String roleCode) {
        User user = login(school, roleCode);
        return jwt.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private User login(Long school, String roleCode) {
        return in(school, () -> {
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
    }
}
