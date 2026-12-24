package com.schoolmanagement.performance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.exams.ExamService;
import com.schoolmanagement.exams.ExamType;
import com.schoolmanagement.exams.MarksService;
import com.schoolmanagement.exams.ResultService;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Student performance, step P2 (owner, 2026-12-16, V86): the whole school by class. Facts only; attendance weighted as
 * on the attendance reports; below the school's minimum; published exam averages only; current Active students; the
 * principal and an admin the principal allows, never a teacher; the school wall and the campus limit.
 *
 * <p>Grade 5 A: Asha present 4 days; Bala present 2, late 1, half day 1 (3.5 of 4 = 87.50%); Chitra absent 3 of 4
 * (25.00%, below 75); Deepa excused all 4 (no days counted, so not below); a transferred student is left out. Section
 * A: 8.5 of 12 counted days, 70.83%. Half-Yearly published (Maths only), Unit Test not.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Student performance: the whole school by class")
class SchoolPerformanceTest {

    private static final String URL = "/api/v1/performance/school";
    private static final List<String> DAYS = List.of("2026-06-01", "2026-06-02", "2026-06-03", "2026-06-04");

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
    @Autowired private ResultService results;

    private PortalFixture fixture;
    private SchoolRef school;
    private SchoolRef other;
    private Long principal;
    private Long otherPrincipal;
    private ExamResponse halfYearly;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Performance");
        other = fixture.school("Performance B");
        principal = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        otherPrincipal = ready(fixture.accountWithRoles(other, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));

        StudentRef asha = fixture.enrolled(school, "Asha", school.sectionA());
        StudentRef bala = fixture.enrolled(school, "Bala", school.sectionA());
        StudentRef chitra = fixture.enrolled(school, "Chitra", school.sectionA());
        StudentRef deepa = fixture.enrolled(school, "Deepa", school.sectionA());
        StudentRef gone = fixture.enrolled(school, "Gone", school.sectionA());
        fixture.enrolled(school, "Ravi", school.sectionB());
        days(asha, "PRESENT", "PRESENT", "PRESENT", "PRESENT");
        days(bala, "PRESENT", "PRESENT", "LATE", "HALF_DAY");
        days(chitra, "ABSENT", "ABSENT", "ABSENT", "PRESENT");
        days(deepa, "EXCUSED", "EXCUSED", "EXCUSED", "EXCUSED");
        days(gone, "ABSENT", "ABSENT", "ABSENT", "ABSENT");
        fixture.setStudentStatus(school, gone, "TRANSFERRED");

        SubjectResponse maths = fixture.as(school, () -> academics.createSubject(new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
        fixture.run(school, () -> academics.addSubjectToClass(school.grade().id(), new ClassSubjectRequest(maths.id(), 100, 40, false)));
        SubjectResponse science = fixture.as(school, () -> academics.createSubject(new SubjectRequest("Science", "SCI", SubjectType.CORE)));
        fixture.run(school, () -> academics.addSubjectToClass(school.grade().id(), new ClassSubjectRequest(science.id(), 100, 40, false)));
        halfYearly = exam("Half-Yearly", LocalDate.of(2026, 9, 1));
        save(paper(halfYearly, maths, LocalDate.of(2026, 9, 1)), school.sectionA(),
                mark(asha, "90"), mark(bala, "70"), mark(chitra, "50"), mark(deepa, "70"));
        // Chitra is marked Absent in Science: left out of Science's average, never a zero.
        save(paper(halfYearly, science, LocalDate.of(2026, 9, 2)), school.sectionA(),
                mark(asha, "80"), mark(bala, "60"), new MarkEntry(chitra.uuid(), null, true, "Fever"), mark(deepa, "70"));
        fixture.run(school, () -> exams.publish(halfYearly.id()));
        ExamResponse unit = exam("Unit Test", LocalDate.of(2026, 10, 5));
        save(paper(unit, maths, LocalDate.of(2026, 10, 5)), school.sectionA(), mark(asha, "10"));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("each class: Active students, weighted attendance, how many below the minimum, published exam averages only")
    void figures() throws Exception {
        JsonNode view = body(principal, get(URL));
        assertThat(new BigDecimal(view.get("minimum").asText())).isEqualByComparingTo("75");
        assertThat(view.get("from").asText()).isEqualTo("2026-04-01");
        JsonNode a = view.get("sections").get(0);
        JsonNode b = view.get("sections").get(1);
        assertThat(a.get("className").asText() + " " + a.get("sectionName").asText()).isEqualTo("Grade 5 A");
        assertThat(b.get("sectionName").asText()).as("in their usual order, not by results").isEqualTo("B");
        assertThat(a.get("students").asInt()).as("the transferred student is not counted").isEqualTo(4);
        // Asha 4 + Bala 3.5 + Chitra 1 = 8.5 of 12 counted days (Deepa's excused days count on neither side).
        assertThat(new BigDecimal(a.get("attendance").asText())).isEqualByComparingTo(new BigDecimal("70.83"));
        assertThat(a.get("belowMinimum").asInt()).as("Chitra only; Deepa has no days counted").isEqualTo(1);
        assertThat(a.get("exams").size()).as("the unpublished Unit Test is not counted").isEqualTo(1);
        JsonNode hy = a.get("exams").get(0);
        assertThat(hy.get("examName").asText()).isEqualTo("Half-Yearly");
        // The overall is the results page's own class average, to the last figure.
        String resultsPage = fixture.as(school, () -> results.classResults(halfYearly.id(), school.sectionA().id()).classAverage());
        assertThat(hy.get("average").asText()).isEqualTo(resultsPage);
        // Subject by subject: Maths over all four; Science over the three with a mark (Chitra absent, not a zero).
        JsonNode mathsRow = hy.get("subjects").get(0);
        JsonNode scienceRow = hy.get("subjects").get(1);
        assertThat(mathsRow.get("subjectName").asText()).isEqualTo("Mathematics");
        assertThat(new BigDecimal(mathsRow.get("average").asText())).isEqualByComparingTo("70");
        assertThat(mathsRow.get("marked").asInt()).isEqualTo(4);
        assertThat(scienceRow.get("subjectName").asText()).isEqualTo("Science");
        assertThat(new BigDecimal(scienceRow.get("average").asText())).as("(80 + 60 + 70) / 3, not / 4").isEqualByComparingTo("70");
        assertThat(scienceRow.get("marked").asInt()).isEqualTo(3);
        assertThat(scienceRow.get("absent").asInt()).isEqualTo(1);
        assertThat(hy.toString()).doesNotContain("Unit Test");
        assertThat(b.path("attendance").isMissingNode() || b.get("attendance").isNull()).as("no days marked yet").isTrue();
        assertThat(view.toString()).doesNotContain("Asha", "rank", "Rank");
    }

    @Test
    @DisplayName("who sees it: the principal; an admin only once the principal turns it on; never a teacher; each school its own")
    void whoSees() throws Exception {
        Long teacher = ready(fixture.teacher(school, "Kavya"));
        assertThat(send(teacher, get(URL)).getStatus()).as("a teacher, though they hold performance:read").isEqualTo(403);

        Long admin = ready(fixture.adminId(school));
        assertThat(send(admin, get(URL)).getStatus()).as("switched off for every admin").isEqualTo(403);
        assertThat(AdminFeature.everything()).doesNotContain(AdminFeature.STUDENT_PERFORMANCE);
        UUID adminUuid = tx.execute(s -> userRepository.findById(admin).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.add(AdminFeature.STUDENT_PERFORMANCE);
        TenantContext.runAs(school.id(), () -> access.change(adminUuid, on, null));
        TenantContext.clear();
        assertThat(body(admin, get(URL)).get("sections").size()).isEqualTo(2);

        JsonNode theirs = body(otherPrincipal, get(URL));
        assertThat(theirs.get("sections").get(0).get("students").asInt()).as("the other school's own classes, empty").isZero();
        assertThat(theirs.toString()).doesNotContain("Half-Yearly");
    }

    @Test
    @DisplayName("the campus limit: a branch admin sees only their campus's classes")
    void campusLimit() throws Exception {
        UUID north = campus("North");
        UUID south = campus("South");
        fixture.run(school, () -> jdbc.update(
                "UPDATE school_classes SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE uuid = ?", south, school.grade().id()));
        Long branch = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        UUID branchUuid = tx.execute(s -> userRepository.findById(branch).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.removeAll(AdminFeature.WHOLE_SCHOOL);
        on.add(AdminFeature.STUDENT_PERFORMANCE);
        TenantContext.runAs(school.id(), () -> access.change(branchUuid, on, north));
        TenantContext.clear();
        assertThat(body(branch, get(URL)).get("sections").size()).as("Grade 5 is South's").isZero();
        assertThat(body(principal, get(URL)).get("sections").size()).isEqualTo(2);
    }

    // =====================================================================

    private void days(StudentRef s, String... statuses) {
        for (int i = 0; i < statuses.length; i++) {
            String day = DAYS.get(i);
            String status = statuses[i];
            fixture.run(school, () -> jdbc.update("""
                    INSERT INTO attendance_records (uuid, school_id, student_id, section_id, session_id, attendance_date,
                                                    status, marked_at, created_at, updated_at)
                    VALUES (gen_random_uuid(), ?, ?, (SELECT section_id FROM enrollments WHERE student_id = ? LIMIT 1),
                            (SELECT id FROM academic_sessions WHERE school_id = ? AND is_current), CAST(? AS DATE), ?,
                            NOW(), NOW(), NOW())""",
                    school.id(), s.id(), s.id(), school.id(), day, status));
        }
    }

    private ExamResponse exam(String name, LocalDate on) {
        return fixture.as(school, () -> exams.create(new ExamRequest(name, ExamType.MIDTERM, new BigDecimal("100"), on, on)));
    }

    private ExamScheduleResponse paper(ExamResponse exam, SubjectResponse subject, LocalDate on) {
        return fixture.as(school, () -> exams.addSchedule(exam.id(), new ExamScheduleRequest(
                school.grade().id(), subject.id(), on, null, null, new BigDecimal("100"), new BigDecimal("40"), null)));
    }

    private void save(ExamScheduleResponse paper, SectionResponse section, MarkEntry... entries) {
        fixture.run(school, () -> marks.save(new SaveMarksRequest(paper.id(), List.of(entries)), section.id()));
    }

    private static MarkEntry mark(StudentRef who, String score) {
        return new MarkEntry(who.uuid(), new BigDecimal(score), false, null);
    }

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        fixture.run(school, () -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, school.id(), name, (name + id.toString().substring(0, 6)).toUpperCase()));
        return id;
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
