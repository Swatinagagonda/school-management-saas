package com.schoolmanagement.people.idcard;

import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.staff.dto.UpdateStaffStatusRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Staff ID cards over HTTP, as a browser asks for them: one member of
 * staff's card, everyone's, who may download which, what a card must never
 * print, the school's choice of details, and the separation of schools.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff ID cards")
class StaffIdCardTest {

    private static final LocalDate JOINED = LocalDate.of(2020, 4, 1);
    private static final LocalDate BORN = LocalDate.of(1987, 5, 20);

    @Autowired private StaffService staff;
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

    private final AtomicInteger phones = new AtomicInteger(10);
    private Long schoolId;
    private LocalDate sessionEnd;
    private String admin;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Staff Cards");
        in(schoolId, () -> {
            School school = schoolRepository.findById(schoolId).orElseThrow();
            school.setAddress("12 MG Road");
            school.setCity("Mysuru");
            return schoolRepository.save(school);
        });
        LocalDate today = in(schoolId, () -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        sessionEnd = start.plusYears(1).minusDays(1);
        in(schoolId, () -> sessionRepository.save(new AcademicSession("Current", start, sessionEnd, true)));
        admin = token(schoolId, "SCHOOL_ADMIN");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("one card: a PDF to save, with the name, the designation, STAFF, and every staff detail")
    void oneCard() throws Exception {
        StaffDetail ravi = hire("Ravi", "Kumar", "Head of Science", "Science", "O+");

        MockHttpServletResponse response = call("/staff/" + ravi.id() + "/id-card", admin);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).isEqualTo("application/pdf");
        assertThat(response.getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("attachment").contains("staff-id-card-" + ravi.employeeNumber() + ".pdf");
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");

        byte[] pdf = response.getContentAsByteArray();
        assertThat(IdCardPdfTest.pageCount(pdf)).isEqualTo(1);
        // The QR code: the link to the verify page with this card's code, the same as check-in uses.
        String link = in(schoolId, () -> staff.card(ravi.id())).qrPayload();
        assertThat(IdCardPdfTest.qr(pdf)).contains(link);
        assertThat(link).matches("HTTPS?://[^/]+/V/[0-9A-F]{32}");
        assertThat(IdCardPdfTest.text(pdf)).contains("STAFF CARDS ", "Ravi Kumar", "Head of Science", "STAFF",
                "EMP ID", ravi.employeeNumber(), "DEPT / SUBJECT", "Science", "BLOOD GROUP", "O+",
                "JOINED", day(JOINED), "VALID TILL", day(sessionEnd), "Principal");
    }

    @Test
    @DisplayName("a card never prints the personal phone, home address, date of birth, email or salary")
    void nothingPrivate() throws Exception {
        StaffDetail ravi = hire("Ravi", "Kumar", "Teacher", "Science", "O+");
        String one = IdCardPdfTest.text(call("/staff/" + ravi.id() + "/id-card", admin).getContentAsByteArray());
        String all = IdCardPdfTest.text(call("/staff/id-cards", admin).getContentAsByteArray());

        for (String text : List.of(one, all)) {
            assertThat(text).doesNotContain(ravi.phone().substring(3), "45 Private Lane", "Hubballi")
                    .doesNotContain(day(BORN), BORN.toString())
                    .doesNotContain("ravi@home.test", "75000", "75,000", "MSc");
        }
    }

    @Test
    @DisplayName("everyone's cards: those working here, on leave included, ten to a page; not those who left")
    void allStaff() throws Exception {
        for (int i = 1; i <= 10; i++) {
            hire("Person" + i, "Rao", "Teacher", null, null);
        }
        StaffDetail away = hire("Away", "OnLeave", "Clerk", null, null);
        in(schoolId, () -> staff.changeStatus(away.id(), new UpdateStaffStatusRequest(StaffStatus.ON_LEAVE, "Leave")));
        StaffDetail gone = hire("Gone", "Resigned", "Driver", null, null);
        in(schoolId, () -> staff.changeStatus(gone.id(), new UpdateStaffStatusRequest(StaffStatus.RESIGNED, "Moved")));

        MockHttpServletResponse response = call("/staff/id-cards", admin);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("staff-id-cards.pdf");
        byte[] pdf = response.getContentAsByteArray();
        assertThat(IdCardPdfTest.pageCount(pdf)).isEqualTo(2);
        assertThat(IdCardPdfTest.text(pdf)).contains("Person1 Rao", "Person10 Rao", "Away OnLeave")
                .doesNotContain("Gone Resigned");
    }

    @Test
    @DisplayName("refused, with the reason: someone who has left, and a school with no staff yet")
    void refused() throws Exception {
        StaffDetail gone = hire("Gone", "Away", "Driver", null, null);
        in(schoolId, () -> staff.changeStatus(gone.id(), new UpdateStaffStatusRequest(StaffStatus.RESIGNED, "Moved")));

        MockHttpServletResponse one = call("/staff/" + gone.id() + "/id-card", admin);
        assertThat(one.getStatus()).isEqualTo(422);
        assertThat(one.getContentAsString()).contains("Only someone who works here gets an ID card. Gone Away has resigned.");

        MockHttpServletResponse empty = call("/staff/id-cards", token(newSchool("Empty"), "SCHOOL_ADMIN"));
        assertThat(empty.getStatus()).isEqualTo(422);
        assertThat(empty.getContentAsString()).contains("No staff are working here yet.");
    }

    @Test
    @DisplayName("cards for those who see staff records: the admin and principal; not a teacher, the clerk or a parent")
    void whoMay() throws Exception {
        StaffDetail ravi = hire("Ravi", "Kumar", "Teacher", null, null);
        String one = "/staff/" + ravi.id() + "/id-card";
        String all = "/staff/id-cards";

        for (String role : List.of("SCHOOL_ADMIN", "PRINCIPAL")) {
            String t = token(schoolId, role);
            assertThat(call(one, t).getStatus()).as(role + " one card").isEqualTo(200);
            assertThat(call(all, t).getStatus()).as(role + " all").isEqualTo(200);
            assertThat(call(all + "/preview", t).getStatus()).as(role + " all preview").isEqualTo(200);
        }
        // A teacher does not see staff records, so not their cards either.
        String teacher = token(schoolId, "TEACHER");
        assertThat(call(one, teacher).getStatus()).as("teacher one card").isEqualTo(403);
        assertThat(call(all, teacher).getStatus()).as("teacher all").isEqualTo(403);
        assertThat(call(all + "/preview", teacher).getStatus()).as("teacher all preview").isEqualTo(403);
        // The clerk prints students' cards, but has no access to staff records (V31).
        String clerk = token(schoolId, "OFFICE_CLERK");
        assertThat(call(one, clerk).getStatus()).as("clerk one card").isEqualTo(403);
        assertThat(call(all, clerk).getStatus()).as("clerk all").isEqualTo(403);
        String parent = token(schoolId, "PARENT");
        assertThat(call(one, parent).getStatus()).as("parent one card").isEqualTo(403);
        assertThat(call(all, parent).getStatus()).as("parent all").isEqualTo(403);
    }

    @Test
    @DisplayName("previews: one card alone, standing up; everyone's first page with the totals")
    void previews() throws Exception {
        StaffDetail ravi = hire("Ravi", "Kumar", "Teacher", null, null);
        for (int i = 2; i <= 11; i++) {
            hire("Person" + i, "Rao", "Teacher", null, null);
        }

        MockHttpServletResponse one = call("/staff/" + ravi.id() + "/id-card/preview", admin);
        assertThat(one.getStatus()).isEqualTo(200);
        assertThat(one.getContentType()).isEqualTo("image/png");
        assertThat(one.getHeader("X-Cards")).isEqualTo("1");
        assertThat(one.getHeader("X-Logo-Check")).isEqualTo("MISSING");
        var card = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(one.getContentAsByteArray()));
        assertThat((double) card.getHeight() / card.getWidth()).isBetween(1.55, 1.62);

        MockHttpServletResponse all = call("/staff/id-cards/preview", admin);
        assertThat(all.getStatus()).isEqualTo(200);
        assertThat(all.getHeader("X-Cards")).isEqualTo("11");
        assertThat(all.getHeader("X-Pages")).isEqualTo("2");
    }

    @Test
    @DisplayName("the school's choice of staff details: only those ticked print; student cards keep theirs")
    void chosenDetails() throws Exception {
        StaffDetail ravi = hire("Ravi", "Kumar", "Teacher", "Science", "O+");
        String design = """
                {"brandColour":"#0D2B54","logoPosition":"HEADER_RIGHT",
                 "fields":["CLASS_SECTION","ROLL_NUMBER","BLOOD_GROUP","VALID_TILL"],
                 "staffFields":["EMPLOYEE_ID","VALID_TILL"]}""";
        MockHttpServletResponse saved = mvc.perform(put("/api/v1/settings/id-card-design")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content(design))
                .andReturn().getResponse();
        assertThat(saved.getStatus()).isEqualTo(200);
        assertThat(saved.getContentAsString()).contains("\"staffFields\":[\"EMPLOYEE_ID\",\"VALID_TILL\"]");

        String text = IdCardPdfTest.text(call("/staff/" + ravi.id() + "/id-card", admin).getContentAsByteArray());
        assertThat(text).contains("EMP ID", ravi.employeeNumber(), "VALID TILL")
                .doesNotContain("DEPT / SUBJECT", "Science", "BLOOD GROUP", "JOINED");

        String none = design.replace("[\"EMPLOYEE_ID\",\"VALID_TILL\"]", "[]");
        MockHttpServletResponse refused = mvc.perform(put("/api/v1/settings/id-card-design")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content(none))
                .andReturn().getResponse();
        assertThat(refused.getStatus()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("Keep at least one detail on staff cards.");
    }

    @Test
    @DisplayName("another school gets 404 for this school's staff member")
    void otherSchool() throws Exception {
        StaffDetail ravi = hire("Ravi", "Kumar", "Teacher", null, null);
        String other = token(newSchool("Other"), "SCHOOL_ADMIN");
        assertThat(call("/staff/" + ravi.id() + "/id-card", other).getStatus()).isEqualTo(404);
        assertThat(call("/staff/" + ravi.id() + "/id-card/preview", other).getStatus()).isEqualTo(404);
        assertThat(call("/staff/" + UUID.randomUUID() + "/id-card", admin).getStatus()).isEqualTo(404);
    }

    // =====================================================================

    /** Someone with every personal detail filled in, so a card can be shown to leave them out. */
    private StaffDetail hire(String first, String last, String designation, String department, String bloodGroup) {
        String phone = "+9190000000" + phones.getAndIncrement();
        StaffRequest request = new StaffRequest(first, last, Gender.MALE, phone, designation, StaffType.TEACHING,
                JOINED, BORN, null, first.toLowerCase() + "@home.test", "45 Private Lane", "Hubballi", department,
                "MSc", 8, new BigDecimal("75000.00"), null, bloodGroup);
        return in(schoolId, () -> staff.hire(request));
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
            return schoolRepository.save(new School(prefix + " " + u, "SC" + u, "sc" + u, premium)).getId();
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
