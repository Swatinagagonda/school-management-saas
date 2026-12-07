package com.schoolmanagement.people.enquiry;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enquiry.dto.EnquiryRequest;
import com.schoolmanagement.people.enquiry.dto.EnquiryResponse;
import com.schoolmanagement.people.enquiry.dto.EnquiryStatusRequest;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentRepository;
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
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Year;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * STEP 2B-c: admission enquiries.
 *
 * <p>A school with Grade 5 A (room for 40) in the current session, signed in
 * as a school admin. Permissions and the separation of schools are checked
 * over HTTP, as a browser would meet them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Admission enquiries")
class EnquiryTest {

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private EnquiryService enquiries;
    @Autowired private EnquiryRepository enquiryRepository;
    @Autowired private StudentService students;
    @Autowired private StudentRepository studentRepository;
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

    private Long schoolId;
    private LocalDate today;
    private ClassResponse grade5;
    private SectionResponse fiveA;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Enquiry");
        signInAs(schoolId, "SCHOOL_ADMIN");
        today = in(schoolId, () -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        in(schoolId, () -> sessionRepository.save(new AcademicSession("Current", start, start.plusYears(1).minusDays(1), true)));
        grade5 = in(schoolId, () -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        fiveA = in(schoolId, () -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private static final LocalDate BORN = LocalDate.of(2015, 6, 15);

    // ------------------------------------------------------------ recording

    @Test
    @DisplayName("an enquiry is numbered by the server, starts New, and keeps what the office typed, trimmed")
    void record() {
        EnquiryResponse e = record("  Meera ", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN);

        assertThat(e.enquiryNumber()).isEqualTo("ENQ-%d-000001".formatted(Year.now().getValue()));
        assertThat(e.status()).isEqualTo(EnquiryStatus.NEW);
        assertThat(e.childFirstName()).isEqualTo("Meera");
        assertThat(e.className()).isEqualTo("Grade 5");
        assertThat(e.classId()).isEqualTo(grade5.id());
        assertThat(e.relationship()).isEqualTo(Relationship.MOTHER);
        assertThat(e.studentId()).isNull();

        assertThat(record("Arjun", "Shah", "Raj", "98450 22222", EnquirySource.PHONE).enquiryNumber())
                .endsWith("-000002");
    }

    @Test
    @DisplayName("the list filters by status, class and search -- names, a phone however typed, the number -- and counts each status")
    void listAndCounts() {
        EnquiryResponse meera = record("Meera", "Iyer", "Lata", "+91 98450 11111", EnquirySource.WALK_IN);
        record("Arjun", "Shah", "Raj", "98450 22222", EnquirySource.PHONE);
        EnquiryResponse kabir = record("Kabir", "Das", "Nisha", "98450 33333", EnquirySource.REFERRAL);
        in(schoolId, () -> enquiries.changeStatus(kabir.id(), status(EnquiryStatus.CONTACTED)));

        assertThat(names(null, null, null)).containsExactly("Kabir", "Arjun", "Meera");
        assertThat(names(null, EnquiryStatus.CONTACTED, null)).containsExactly("Kabir");
        assertThat(names("iyer", null, null)).containsExactly("Meera");
        assertThat(names("lata", null, null)).containsExactly("Meera");
        assertThat(names("9845011111", null, null)).containsExactly("Meera");
        assertThat(names(meera.enquiryNumber(), null, null)).containsExactly("Meera");
        assertThat(names(null, null, grade5.id())).containsExactly("Kabir", "Arjun", "Meera");
        assertThat(names(null, null, UUID.randomUUID())).isEmpty();

        var counts = in(schoolId, () -> enquiries.counts());
        assertThat(counts.byStatus()).containsEntry(EnquiryStatus.NEW, 2L)
                .containsEntry(EnquiryStatus.CONTACTED, 1L)
                .containsEntry(EnquiryStatus.ADMITTED, 0L);
        assertThat(counts.open()).isEqualTo(3);
    }

    @Test
    @DisplayName("open only, for the dashboard: booked visits first, soonest first, then the newest; never admitted or closed, never another school's")
    void openOnly() throws Exception {
        record("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN);
        UUID arjun = record("Arjun", "Shah", "Raj", "98450 22222", EnquirySource.PHONE).id();
        UUID kabir = record("Kabir", "Das", "Nisha", "98450 33333", EnquirySource.REFERRAL).id();
        UUID tara = record("Tara", "Rao", "Uma", "98450 44444", EnquirySource.WALK_IN).id();
        UUID ravi = record("Ravi", "Nair", "Anu", "98450 55555", EnquirySource.PHONE).id();
        UUID isha = record("Isha", "Sen", "Rita", "98450 66666", EnquirySource.WEBSITE).id();
        change(arjun, new EnquiryStatusRequest(EnquiryStatus.VISIT_BOOKED, today.plusDays(3), null, null));
        change(kabir, new EnquiryStatusRequest(EnquiryStatus.VISIT_BOOKED, today, LocalTime.of(10, 30), null));
        change(tara, new EnquiryStatusRequest(EnquiryStatus.VISIT_BOOKED, today, LocalTime.of(9, 0), null));
        change(ravi, new EnquiryStatusRequest(EnquiryStatus.CLOSED, null, null, "Moved away"));
        change(isha, status(EnquiryStatus.CONTACTED));

        String principal = token(schoolId, "PRINCIPAL");
        String body = mvc.perform(get("/api/v1/enquiries").param("open", "true").param("size", "5")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + principal))
                .andReturn().getResponse().getContentAsString();
        assertThat(firstNames(body)).containsExactly("Tara", "Kabir", "Arjun", "Isha", "Meera");
        assertThat(body).contains("\"totalElements\":5");

        // Without open, the list is as before: newest first, closed ones included.
        assertThat(names(null, null, null)).containsExactly("Isha", "Ravi", "Tara", "Kabir", "Arjun", "Meera");

        String teacher = token(schoolId, "TEACHER");
        assertThat(status(get("/api/v1/enquiries").param("open", "true"), teacher)).isEqualTo(403);
        String otherAdmin = token(newSchool("Other"), "SCHOOL_ADMIN");
        assertThat(mvc.perform(get("/api/v1/enquiries").param("open", "true")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherAdmin))
                .andReturn().getResponse().getContentAsString()).contains("\"totalElements\":0");
    }

    private static List<String> firstNames(String body) {
        var matcher = java.util.regex.Pattern.compile("\"childFirstName\":\"([^\"]+)\"").matcher(body);
        var names = new java.util.ArrayList<String>();
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    // --------------------------------------------------------------- status

    @Test
    @DisplayName("New, Contacted, Visit booked (a day, maybe a time, booked again), Closed with a reason, reopened as New")
    void statusPath() {
        UUID id = record("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN).id();

        assertThat(change(id, status(EnquiryStatus.CONTACTED)).status()).isEqualTo(EnquiryStatus.CONTACTED);

        EnquiryResponse booked = change(id, new EnquiryStatusRequest(EnquiryStatus.VISIT_BOOKED,
                today.plusDays(2), LocalTime.of(10, 30), null));
        assertThat(booked.visitOn()).isEqualTo(today.plusDays(2));
        assertThat(booked.visitTime()).isEqualTo(LocalTime.of(10, 30));

        // Booked again for another day; the time is optional.
        EnquiryResponse rebooked = change(id, new EnquiryStatusRequest(EnquiryStatus.VISIT_BOOKED, today, null, null));
        assertThat(rebooked.visitOn()).isEqualTo(today);
        assertThat(rebooked.visitTime()).isNull();

        EnquiryResponse closed = change(id, new EnquiryStatusRequest(EnquiryStatus.CLOSED, null, null, " Chose another school "));
        assertThat(closed.closedReason()).isEqualTo("Chose another school");
        assertThat(closed.visitOn()).isNull();

        EnquiryResponse reopened = change(id, status(EnquiryStatus.NEW));
        assertThat(reopened.status()).isEqualTo(EnquiryStatus.NEW);
        assertThat(reopened.closedReason()).isNull();
    }

    @Test
    @DisplayName("refused: choosing Admitted, a visit without a day or in the past, closing without a reason, following up a closed one, reopening an open one")
    void statusRefusals() {
        UUID id = record("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN).id();

        assertRefused(id, status(EnquiryStatus.ADMITTED), "by admitting the child");
        assertRefused(id, status(EnquiryStatus.VISIT_BOOKED), "day of the visit");
        assertRefused(id, new EnquiryStatusRequest(EnquiryStatus.VISIT_BOOKED, today.minusDays(1), null, null), "has passed");
        assertRefused(id, new EnquiryStatusRequest(EnquiryStatus.CLOSED, null, null, "   "), "why");
        assertRefused(id, status(EnquiryStatus.NEW), "Only a closed enquiry");

        change(id, new EnquiryStatusRequest(EnquiryStatus.CLOSED, null, null, "No seats in Grade 5"));
        assertRefused(id, status(EnquiryStatus.CONTACTED), "reopened before");

        // Nothing refused left a trace.
        assertThat(in(schoolId, () -> enquiries.get(id)).status()).isEqualTo(EnquiryStatus.CLOSED);
    }

    // ---------------------------------------------------------------- admit

    @Test
    @DisplayName("admitting from an enquiry admits through the normal admission and links the student, in one step")
    void admit() {
        UUID id = record("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN).id();
        change(id, status(EnquiryStatus.CONTACTED));

        StudentDetail meera = in(schoolId, () -> enquiries.admit(id, admission("Meera", "Iyer", "Lata", "98450 11111")));

        assertThat(meera.admissionNumber()).isNotBlank();
        EnquiryResponse after = in(schoolId, () -> enquiries.get(id));
        assertThat(after.status()).isEqualTo(EnquiryStatus.ADMITTED);
        assertThat(after.studentId()).isEqualTo(meera.id());
        assertThat(after.studentAdmissionNumber()).isEqualTo(meera.admissionNumber());

        // A record of what happened: not edited, not moved on, not admitted twice.
        long before = in(schoolId, () -> studentRepository.count());
        assertThatThrownBy(() -> in(schoolId, () -> enquiries.admit(id, admission("Meera", "Iyer", "Lata", "98450 11111"))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already been admitted as " + meera.admissionNumber());
        assertThat(in(schoolId, () -> studentRepository.count())).isEqualTo(before);
        assertRefused(id, new EnquiryStatusRequest(EnquiryStatus.CLOSED, null, null, "Changed mind"), "already been admitted");
        assertThatThrownBy(() -> in(schoolId, () -> enquiries.update(id, request("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("an admission that fails leaves the enquiry as it was and no student behind")
    void admitAllOrNothing() {
        UUID id = record("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN).id();
        long before = in(schoolId, () -> studentRepository.count());

        StudentRequest intoNowhere = withSection(admission("Meera", "Iyer", "Lata", "98450 11111"), UUID.randomUUID());
        assertThatThrownBy(() -> in(schoolId, () -> enquiries.admit(id, intoNowhere)))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThat(in(schoolId, () -> studentRepository.count())).isEqualTo(before);
        assertThat(in(schoolId, () -> enquiries.get(id)).status()).isEqualTo(EnquiryStatus.NEW);
    }

    @Test
    @DisplayName("a closed enquiry is reopened before it is admitted")
    void admitClosed() {
        UUID id = record("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN).id();
        change(id, new EnquiryStatusRequest(EnquiryStatus.CLOSED, null, null, "No reply"));

        assertThatThrownBy(() -> in(schoolId, () -> enquiries.admit(id, admission("Meera", "Iyer", "Lata", "98450 11111"))))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Reopen");
    }

    @Test
    @DisplayName("the database itself refuses Admitted without a student, and a visit without a day")
    void databaseRules() {
        UUID id = record("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN).id();

        assertBroken(id, "UPDATE admission_enquiries SET status = 'ADMITTED' WHERE uuid = :id", "ck_admission_enquiries_admitted");
        assertBroken(id, "UPDATE admission_enquiries SET status = 'VISIT_BOOKED' WHERE uuid = :id", "ck_admission_enquiries_visit");
        assertBroken(id, "UPDATE admission_enquiries SET status = 'CLOSED' WHERE uuid = :id", "ck_admission_enquiries_closed");
    }

    private void assertBroken(UUID id, String sql, String constraint) {
        assertThatThrownBy(() -> in(schoolId, () -> entityManager.createNativeQuery(sql)
                .setParameter("id", id).executeUpdate()))
                .as(sql)
                .rootCause()
                .hasMessageContaining(constraint);
    }

    // ---------------------------------------------------- who, and which school

    @Test
    @DisplayName("over HTTP: a teacher sees nothing, the principal reads only, the clerk records and admits")
    void permissions() throws Exception {
        UUID id = record("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN).id();
        String teacher = token(schoolId, "TEACHER");
        String principal = token(schoolId, "PRINCIPAL");
        String clerk = token(schoolId, "OFFICE_CLERK");

        assertThat(status(get("/api/v1/enquiries"), teacher)).isEqualTo(403);
        assertThat(status(get("/api/v1/enquiries"), principal)).isEqualTo(200);
        assertThat(status(get("/api/v1/enquiries/" + id), principal)).isEqualTo(200);
        // The principal manages enquiries since V77 (owner, 2026-12-06).
        assertThat(status(post("/api/v1/enquiries").contentType("application/json").content(json("Arjun")), principal)).isNotEqualTo(403);
        assertThat(status(post("/api/v1/enquiries/" + id + "/status").contentType("application/json")
                .content("{\"status\":\"CONTACTED\"}"), principal)).isNotEqualTo(403);

        assertThat(status(post("/api/v1/enquiries").contentType("application/json").content(json("Arjun")), clerk)).isEqualTo(201);
        assertThat(status(post("/api/v1/students").param("enquiryId", id.toString())
                .contentType("application/json").content(ADMISSION), clerk)).isEqualTo(201);
        assertThat(in(schoolId, () -> enquiries.get(id)).status()).isEqualTo(EnquiryStatus.ADMITTED);
    }

    @Test
    @DisplayName("another school gets 404 for this school's enquiry, cannot admit from it, and lists none")
    void otherSchool() throws Exception {
        UUID id = record("Meera", "Iyer", "Lata", "98450 11111", EnquirySource.WALK_IN).id();
        Long other = newSchool("Other");
        String admin = token(other, "SCHOOL_ADMIN");

        assertThat(status(get("/api/v1/enquiries/" + id), admin)).isEqualTo(404);
        assertThat(status(post("/api/v1/enquiries/" + id + "/status").contentType("application/json")
                .content("{\"status\":\"CONTACTED\"}"), admin)).isEqualTo(404);
        assertThat(status(post("/api/v1/students").param("enquiryId", id.toString())
                .contentType("application/json").content(ADMISSION), admin)).isEqualTo(404);
        assertThat(mvc.perform(get("/api/v1/enquiries").header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
                .andReturn().getResponse().getContentAsString()).contains("\"totalElements\":0");

        assertThat(in(schoolId, () -> enquiries.get(id)).status()).isEqualTo(EnquiryStatus.NEW);
    }

    @Test
    @DisplayName("a phone number with letters in it is refused before it is saved")
    void badPhone() throws Exception {
        String clerk = token(schoolId, "OFFICE_CLERK");
        String body = json("Arjun").replace("98450 22222", "98450 1234x");
        assertThat(status(post("/api/v1/enquiries").contentType("application/json").content(body), clerk)).isEqualTo(400);
    }

    // -------------------------------------------------------------- helpers

    private static final String ADMISSION = """
            {"firstName":"Meera","lastName":"Iyer","dateOfBirth":"2015-06-15","gender":"FEMALE",
             "admissionDate":"%s",
             "guardians":[{"firstName":"Lata","lastName":"Iyer","phone":"98450 11111","relationship":"MOTHER",
                           "primary":true,"emergencyContact":true,"canPickup":true}]}
            """.formatted(LocalDate.now().minusDays(1));

    private String json(String child) {
        return """
                {"childFirstName":"%s","childLastName":"Shah","classId":"%s",
                 "parentFirstName":"Raj","parentLastName":"Shah","relationship":"FATHER",
                 "phone":"98450 22222","source":"PHONE"}
                """.formatted(child, grade5.id());
    }

    private int status(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String token)
            throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse().getStatus();
    }

    private EnquiryRequest request(String child, String last, String parent, String phone, EnquirySource source) {
        return new EnquiryRequest(child, last, BORN, Gender.FEMALE, grade5.id(),
                parent, last, Relationship.MOTHER, phone, null, source, "Wants a seat this year");
    }

    private EnquiryResponse record(String child, String last, String parent, String phone, EnquirySource source) {
        return in(schoolId, () -> enquiries.create(request(child, last, parent, phone, source)));
    }

    private EnquiryResponse change(UUID id, EnquiryStatusRequest request) {
        return in(schoolId, () -> enquiries.changeStatus(id, request));
    }

    private static EnquiryStatusRequest status(EnquiryStatus status) {
        return new EnquiryStatusRequest(status, null, null, null);
    }

    private void assertRefused(UUID id, EnquiryStatusRequest request, String message) {
        assertThatThrownBy(() -> change(id, request))
                .as(request.toString())
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining(message);
    }

    private List<String> names(String search, EnquiryStatus status, UUID classId) {
        return in(schoolId, () -> enquiries.list(search, status, classId,
                        PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "id"))))
                .content().stream().map(EnquiryResponse::childFirstName).toList();
    }

    private StudentRequest admission(String first, String last, String parent, String phone) {
        return new StudentRequest(first, last, BORN, Gender.FEMALE, today, null, null, null, null, null,
                null, null, null, null,
                List.of(new GuardianRequest(parent, last, phone, null, null, null, null,
                        Relationship.MOTHER, true, true, true, null)),
                fiveA.id(), null);
    }

    private static StudentRequest withSection(StudentRequest r, UUID sectionId) {
        return new StudentRequest(r.firstName(), r.lastName(), r.dateOfBirth(), r.gender(), r.admissionDate(),
                r.campusId(), r.bloodGroup(), r.nationality(), r.religion(), r.previousSchool(), r.phone(), r.email(),
                r.address(), r.city(), r.guardians(), sectionId, r.rollNumber());
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "EQ" + u, "eq" + u, premium)).getId();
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
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Enquiry", "Office");
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });
    }
}
