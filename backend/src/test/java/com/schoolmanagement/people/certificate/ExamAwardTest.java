package com.schoolmanagement.people.certificate;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.exams.ExamService;
import com.schoolmanagement.exams.ExamType;
import com.schoolmanagement.exams.MarksService;
import com.schoolmanagement.exams.dto.ExamRequest;
import com.schoolmanagement.exams.dto.ExamResponse;
import com.schoolmanagement.exams.dto.ExamScheduleRequest;
import com.schoolmanagement.exams.dto.ExamScheduleResponse;
import com.schoolmanagement.exams.dto.MarkEntry;
import com.schoolmanagement.exams.dto.SaveMarksRequest;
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
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Academic Excellence and Most Improved Student suggested from published exam results (owner, 2026-12-15, step C4).
 *
 * <p>Grade 5 A, Maths and Science out of 100 each. Half-Yearly (weightage 40, 1-10 Sept) and Final (60, 21-25 Sept):
 * <pre>
 *            Half-Yearly       Final       combined 40/60
 *   Asha     90 + 90 = 90%     80%         36 + 48 = 84
 *   Bala     90 + 90 = 90%     70%         36 + 42 = 78
 *   Chitra   50 + 50 = 50%     85%         20 + 51 = 71
 *   Deepa    Maths absent      60%         incomplete
 * </pre>
 * Half-Yearly alone: Asha and Bala tie for first. Combined: Asha first. Most improved, Half-Yearly to Final: Chitra.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Student certificates: toppers and the most improved from exam results")
class ExamAwardTest {

    private static final String CERTS = "/api/v1/certificates";
    private static final LocalDate HY_START = LocalDate.of(2026, 9, 1);
    private static final LocalDate HY_END = LocalDate.of(2026, 9, 10);
    private static final LocalDate FINAL_START = LocalDate.of(2026, 9, 21);
    private static final LocalDate FINAL_END = LocalDate.of(2026, 9, 25);

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;
    @Autowired private AcademicStructureService academics;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;

    private PortalFixture fixture;
    private SchoolRef school;
    private SchoolRef other;
    private Long principal;
    private Long otherPrincipal;
    private StudentRef asha;
    private StudentRef bala;
    private StudentRef chitra;
    private StudentRef deepa;
    private ExamResponse halfYearly;
    private ExamResponse finalExam;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Toppers");
        other = fixture.school("Toppers B");
        principal = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        otherPrincipal = ready(fixture.accountWithRoles(other, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        asha = fixture.enrolled(school, "Asha", school.sectionA());
        bala = fixture.enrolled(school, "Bala", school.sectionA());
        chitra = fixture.enrolled(school, "Chitra", school.sectionA());
        deepa = fixture.enrolled(school, "Deepa", school.sectionA());

        SubjectResponse maths = fixture.as(school, () -> academics.createSubject(new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
        SubjectResponse science = fixture.as(school, () -> academics.createSubject(new SubjectRequest("Science", "SCI", SubjectType.CORE)));
        for (SubjectResponse s : List.of(maths, science)) {
            fixture.run(school, () -> academics.addSubjectToClass(school.grade().id(), new ClassSubjectRequest(s.id(), 100, 40, false)));
        }

        halfYearly = exam("Half-Yearly", "40", HY_START, HY_END);
        save(paper(halfYearly, maths, HY_START), mark(asha, "90"), mark(bala, "90"), mark(chitra, "50"),
                new MarkEntry(deepa.uuid(), null, true, "Fever"));
        save(paper(halfYearly, science, HY_START), mark(asha, "90"), mark(bala, "90"), mark(chitra, "50"), mark(deepa, "70"));
        finalExam = exam("Final", "60", FINAL_START, FINAL_END);
        save(paper(finalExam, maths, FINAL_START), mark(asha, "80"), mark(bala, "70"), mark(chitra, "85"), mark(deepa, "60"));
        save(paper(finalExam, science, FINAL_START), mark(asha, "80"), mark(bala, "70"), mark(chitra, "85"), mark(deepa, "60"));
        fixture.run(school, () -> exams.publish(halfYearly.id()));
        fixture.run(school, () -> exams.publish(finalExam.id()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("one exam: the marksheet's rank; a tie for first suggests both; incomplete never suggested; nothing issued")
    void oneExamToppers() throws Exception {
        JsonNode found = toppers(principal, halfYearly.id());
        assertThat(found.get("from").asText()).isEqualTo("2026-09-01");
        assertThat(found.get("to").asText()).isEqualTo("2026-09-10");
        Map<String, JsonNode> by = byName(found);
        assertThat(by.get("Asha").get("standing").asText()).isEqualTo("SUGGESTED");
        assertThat(by.get("Bala").get("standing").asText()).as("a tie shares first place").isEqualTo("SUGGESTED");
        assertThat(by.get("Asha").get("rank").asInt()).isEqualTo(1);
        assertThat(by.get("Bala").get("rank").asInt()).isEqualTo(1);
        assertThat(by.get("Chitra").get("standing").asText()).isEqualTo("NOT_SUGGESTED");
        assertThat(by.get("Chitra").get("rank").asInt()).isEqualTo(3);
        assertThat(by.get("Deepa").get("standing").asText()).as("a paper marked Absent").isEqualTo("INCOMPLETE");
        assertThat(by.get("Asha").get("line").asText()).isEqualTo("for securing first place in class in the Half-Yearly");
        assertThat(count()).isZero();
    }

    @Test
    @DisplayName("several exams: combined by weightage, as the combined result card; the period spans them")
    void combinedToppers() throws Exception {
        JsonNode found = toppers(principal, halfYearly.id(), finalExam.id());
        Map<String, JsonNode> by = byName(found);
        assertThat(by.get("Asha").get("standing").asText()).isEqualTo("SUGGESTED");
        assertThat(new BigDecimal(by.get("Asha").get("percentage").asText())).isEqualByComparingTo("84");
        assertThat(by.get("Bala").get("standing").asText()).isEqualTo("NOT_SUGGESTED");
        assertThat(by.get("Bala").get("rank").asInt()).isEqualTo(2);
        assertThat(by.get("Deepa").get("standing").asText()).isEqualTo("INCOMPLETE");
        assertThat(found.get("from").asText()).isEqualTo("2026-09-01");
        assertThat(found.get("to").asText()).isEqualTo("2026-09-25");
        assertThat(by.get("Asha").get("line").asText()).isEqualTo("for securing first place in class in the Half-Yearly and Final");
    }

    @Test
    @DisplayName("most improved: the biggest rise between two published exams; missing either exam is left out")
    void mostImproved() throws Exception {
        JsonNode found = body(principal, get(CERTS + "/most-improved?sectionId=" + school.sectionA().id()
                + "&firstExamId=" + finalExam.id() + "&secondExamId=" + halfYearly.id()));
        Map<String, JsonNode> by = byName(found);
        assertThat(by.get("Chitra").get("standing").asText()).isEqualTo("SUGGESTED");
        assertThat(new BigDecimal(by.get("Chitra").get("rise").asText())).isEqualByComparingTo("35");
        assertThat(by.get("Asha").get("standing").asText()).isEqualTo("NOT_SUGGESTED");
        assertThat(by.get("Deepa").get("standing").asText()).isEqualTo("INCOMPLETE");
        assertThat(by.get("Chitra").get("line").asText()).contains("from 50.00% in the Half-Yearly to 85.00% in the Final");
        assertThat(found.get("from").asText()).as("in order, whichever was given first").isEqualTo("2026-09-01");
        assertThat(found.get("to").asText()).isEqualTo("2026-09-25");
    }

    @Test
    @DisplayName("published exams only; former students are never suggested")
    void publishedAndCurrentOnly() throws Exception {
        ExamResponse unit = exam("Unit Test", "100", LocalDate.of(2026, 10, 5), LocalDate.of(2026, 10, 5));
        JsonNode list = body(principal, get(CERTS + "/exams?sectionId=" + school.sectionA().id()));
        List<String> names = new java.util.ArrayList<>();
        list.forEach(x -> names.add(x.get("name").asText()));
        assertThat(names).containsExactly("Half-Yearly", "Final");
        MockHttpServletResponse draft = send(principal, toppersUrl(unit.id()));
        assertThat(draft.getStatus()).isEqualTo(422);
        assertThat(draft.getContentAsString()).contains("not published");

        fixture.setStudentStatus(school, asha, "GRADUATED");
        Map<String, JsonNode> by = byName(toppers(principal, halfYearly.id()));
        assertThat(by).doesNotContainKey("Asha");
        assertThat(by.get("Bala").get("standing").asText()).isEqualTo("SUGGESTED");
    }

    @Test
    @DisplayName("the issue checks again: only the topper or the most improved, with the exams' own dates; then \"already has it\"")
    void issueChecksAgain() throws Exception {
        String hy = "[\"" + halfYearly.id() + "\"]";
        String both = "[\"" + halfYearly.id() + "\",\"" + finalExam.id() + "\"]";
        MockHttpServletResponse notFirst = issue(award(chitra, "ACADEMIC_EXCELLENCE", hy, "2026-09-01", "2026-09-10"));
        assertThat(notFirst.getStatus()).isEqualTo(422);
        assertThat(notFirst.getContentAsString()).contains("not first in class");
        assertThat(issue(award(asha, "ACADEMIC_EXCELLENCE", hy, "2026-09-01", "2026-09-05")).getStatus())
                .as("not the exams' dates").isEqualTo(422);
        assertThat(issue(award(asha, "ACADEMIC_EXCELLENCE", hy, "2026-09-01", "2026-09-10"),
                award(chitra, "ACADEMIC_EXCELLENCE", hy, "2026-09-01", "2026-09-10")).getStatus()).as("all or none").isEqualTo(422);
        assertThat(count()).isZero();

        assertThat(issue(award(asha, "ACADEMIC_EXCELLENCE", hy, "2026-09-01", "2026-09-10"),
                award(bala, "ACADEMIC_EXCELLENCE", hy, "2026-09-01", "2026-09-10")).getStatus()).as("both tied").isEqualTo(201);
        assertThat(byName(toppers(principal, halfYearly.id())).get("Asha").get("standing").asText()).isEqualTo("ALREADY_HAS");

        assertThat(issue(award(asha, "MOST_IMPROVED", both, "2026-09-01", "2026-09-25")).getStatus()).isEqualTo(422);
        assertThat(issue(award(chitra, "MOST_IMPROVED", both, "2026-09-01", "2026-09-25")).getStatus()).isEqualTo(201);
        // Chosen by hand, without exams, as before.
        assertThat(issue(award(deepa, "ACADEMIC_EXCELLENCE", null, null, null)).getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("the school wall, the campus limit and the switch")
    void wallCampusAndSwitch() throws Exception {
        assertThat(send(otherPrincipal, toppersUrl(halfYearly.id())).getStatus()).isEqualTo(404);
        assertThat(send(otherPrincipal, get(CERTS + "/exams?sectionId=" + school.sectionA().id())).getStatus()).isEqualTo(404);

        UUID north = campus("North");
        UUID south = campus("South");
        fixture.run(school, () -> jdbc.update(
                "UPDATE school_classes SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE uuid = ?",
                south, school.grade().id()));
        Long branch = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        assertThat(send(branch, toppersUrl(halfYearly.id())).getStatus()).as("switch off").isEqualTo(403);
        UUID branchUuid = tx.execute(s -> userRepository.findById(branch).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.removeAll(AdminFeature.WHOLE_SCHOOL);
        on.add(AdminFeature.CERTIFICATES);
        TenantContext.runAs(school.id(), () -> access.change(branchUuid, on, north));
        TenantContext.clear();
        assertThat(send(branch, toppersUrl(halfYearly.id())).getStatus()).as("South's class").isEqualTo(404);
        assertThat(send(branch, get(CERTS + "/exams?sectionId=" + school.sectionA().id())).getStatus()).isEqualTo(404);
    }

    // =====================================================================

    private ExamResponse exam(String name, String weightage, LocalDate start, LocalDate end) {
        return fixture.as(school, () -> exams.create(new ExamRequest(name, ExamType.MIDTERM, new BigDecimal(weightage), start, end)));
    }

    private ExamScheduleResponse paper(ExamResponse exam, SubjectResponse subject, LocalDate on) {
        return fixture.as(school, () -> exams.addSchedule(exam.id(), new ExamScheduleRequest(
                school.grade().id(), subject.id(), on, null, null, new BigDecimal("100"), new BigDecimal("40"), null)));
    }

    private void save(ExamScheduleResponse paper, MarkEntry... entries) {
        fixture.run(school, () -> marks.save(new SaveMarksRequest(paper.id(), List.of(entries)), school.sectionA().id()));
    }

    private static MarkEntry mark(StudentRef who, String score) {
        return new MarkEntry(who.uuid(), new BigDecimal(score), false, null);
    }

    private JsonNode toppers(Long user, UUID... examIds) throws Exception {
        return body(user, toppersUrl(examIds));
    }

    private MockHttpServletRequestBuilder toppersUrl(UUID... examIds) {
        StringBuilder ids = new StringBuilder();
        for (UUID id : examIds) {
            ids.append(ids.isEmpty() ? "" : ",").append(id);
        }
        return get(CERTS + "/toppers?sectionId=" + school.sectionA().id() + "&examIds=" + ids);
    }

    private String award(StudentRef student, String kind, String examIds, String from, String to) {
        return "{\"studentId\":\"" + student.uuid() + "\",\"kind\":\"" + kind + "\""
                + (examIds == null ? "" : ",\"examIds\":" + examIds)
                + (from == null ? "" : ",\"periodFrom\":\"" + from + "\",\"periodTo\":\"" + to + "\"") + "}";
    }

    private MockHttpServletResponse issue(String... awards) throws Exception {
        return send(principal, post(CERTS).contentType(MediaType.APPLICATION_JSON)
                .content("{\"awards\":[" + String.join(",", awards) + "]}"));
    }

    private Long count() {
        return TenantContext.runAs(school.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM student_certificates", Long.class)));
    }

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        fixture.run(school, () -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, school.id(), name, (name + id.toString().substring(0, 6)).toUpperCase()));
        return id;
    }

    private Map<String, JsonNode> byName(JsonNode found) {
        Map<String, JsonNode> by = new HashMap<>();
        found.get("students").forEach(r -> by.put(r.get("studentName").asText().split(" ")[0], r));
        return by;
    }

    private JsonNode body(Long user, MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse reply = send(user, request);
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(200);
        return json.readTree(reply.getContentAsString());
    }

    private Long ready(Long userId) {
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", userId);
        return userId;
    }

    private MockHttpServletResponse send(Long userId, MockHttpServletRequestBuilder request) throws Exception {
        User user = tx.execute(s -> userRepository.findById(userId).orElseThrow());
        String token = jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andReturn().getResponse();
    }
}
