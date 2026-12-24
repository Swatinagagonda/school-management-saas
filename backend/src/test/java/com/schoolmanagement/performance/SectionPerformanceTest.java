package com.schoolmanagement.performance;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Student performance, step P3 (owner, 2026-12-16): one class, for its class teacher or the principal.
 *
 * <p>Grade 5 A, Maths and Science (pass 40 of 100). Half-Yearly then Final, both published; a Unit Test not.
 * <pre>
 *            Half-Yearly            Final                 attendance
 *   Asha     90, 90  (90%)          85, 85  (85%)         4 of 4
 *   Bala     80, 80  (80%)          60, 70  (65%)  fall   4 of 4
 *   Chitra   60, 60  (60%)          30, 70  (50%)         1 of 4 (below 75)   below pass in Maths
 *   Deepa    70, 70  (70%)          Absent, 70            4 of 4 (Absent is not a fail)
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Student performance: one class")
class SectionPerformanceTest {

    private static final List<String> DAYS = List.of("2026-06-01", "2026-06-02", "2026-06-03", "2026-06-04");

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;
    @Autowired private AcademicStructureService academics;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;

    private PortalFixture fixture;
    private SchoolRef school;
    private SchoolRef other;
    private Long principal;
    private Long classTeacher;
    private Long anotherTeacher;
    private Long otherPrincipal;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Class performance");
        other = fixture.school("Class performance B");
        principal = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        otherPrincipal = ready(fixture.accountWithRoles(other, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        classTeacher = ready(fixture.teacher(school, "Kavya"));
        anotherTeacher = ready(fixture.teacher(school, "Ramesh"));
        fixture.run(school, () -> jdbc.update(
                "UPDATE sections SET class_teacher_id = (SELECT id FROM staff WHERE user_id = ?) WHERE uuid = ?",
                classTeacher, school.sectionA().id()));

        StudentRef asha = fixture.enrolled(school, "Asha", school.sectionA());
        StudentRef bala = fixture.enrolled(school, "Bala", school.sectionA());
        StudentRef chitra = fixture.enrolled(school, "Chitra", school.sectionA());
        StudentRef deepa = fixture.enrolled(school, "Deepa", school.sectionA());
        days(asha, "PRESENT", "PRESENT", "PRESENT", "PRESENT");
        days(bala, "PRESENT", "PRESENT", "PRESENT", "PRESENT");
        days(chitra, "ABSENT", "ABSENT", "ABSENT", "PRESENT");
        days(deepa, "PRESENT", "PRESENT", "PRESENT", "PRESENT");

        SubjectResponse maths = subject("Mathematics", "MATH");
        SubjectResponse science = subject("Science", "SCI");
        ExamResponse hy = exam("Half-Yearly", LocalDate.of(2026, 9, 1));
        save(paper(hy, maths), mark(asha, "90"), mark(bala, "80"), mark(chitra, "60"), mark(deepa, "70"));
        save(paper(hy, science), mark(asha, "90"), mark(bala, "80"), mark(chitra, "60"), mark(deepa, "70"));
        ExamResponse fin = exam("Final", LocalDate.of(2026, 11, 2));
        save(paper(fin, maths), mark(asha, "85"), mark(bala, "60"), mark(chitra, "30"), new MarkEntry(deepa.uuid(), null, true, "Ill"));
        save(paper(fin, science), mark(asha, "85"), mark(bala, "70"), mark(chitra, "70"), mark(deepa, "70"));
        fixture.run(school, () -> exams.publish(hy.id()));
        fixture.run(school, () -> exams.publish(fin.id()));
        ExamResponse unit = exam("Unit Test", LocalDate.of(2026, 12, 1));
        save(paper(unit, maths), mark(asha, "5"));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("the class teacher: their own class only; each student's marks subject by subject in each published exam")
    void classTeacher() throws Exception {
        JsonNode mine = body(classTeacher, get("/api/v1/performance/sections"));
        assertThat(mine.size()).isEqualTo(1);
        assertThat(mine.get(0).get("sectionName").asText()).isEqualTo("A");

        JsonNode view = body(classTeacher, get("/api/v1/performance/sections/" + school.sectionA().id()));
        assertThat(view.get("exams").size()).as("Half-Yearly and Final; the Unit Test is not published").isEqualTo(2);
        assertThat(view.get("exams").get(0).get("examName").asText()).isEqualTo("Half-Yearly");
        assertThat(view.get("exams").get(0).get("papers").size()).isEqualTo(2);
        Map<String, JsonNode> by = byName(view.get("students"));
        JsonNode bala = by.get("Bala");
        assertThat(new BigDecimal(bala.get("exams").get(1).get("percentage").asText())).isEqualByComparingTo("65");
        assertThat(bala.get("exams").get(1).get("marks").get(0).get("marks").asText()).startsWith("60");
        JsonNode deepaFinal = by.get("Deepa").get("exams").get(1);
        assertThat(deepaFinal.get("marks").get(0).get("absent").asBoolean()).isTrue();
        assertThat(deepaFinal.get("marks").get(0).path("passed").isMissingNode()
                || deepaFinal.get("marks").get(0).get("passed").isNull()).as("Absent is not a fail").isTrue();
        assertThat(view.toString()).doesNotContain("Unit Test", "rank", "Rank");
        assertThat(new BigDecimal(by.get("Chitra").get("attendance").asText())).isEqualByComparingTo("25");
        assertThat(by.get("Chitra").get("belowMinimum").asBoolean()).isTrue();

        // Not the class teacher of B, and another teacher is not A's.
        assertThat(send(classTeacher, get("/api/v1/performance/sections/" + school.sectionB().id())).getStatus()).isEqualTo(403);
        assertThat(send(anotherTeacher, get("/api/v1/performance/sections/" + school.sectionA().id())).getStatus()).isEqualTo(403);
        assertThat(body(anotherTeacher, get("/api/v1/performance/sections")).size()).isZero();
    }

    @Test
    @DisplayName("needs attention, as facts: low attendance, a fall of 10 points or more, below the pass mark (never for Absent)")
    void needsAttention() throws Exception {
        JsonNode view = body(classTeacher, get("/api/v1/performance/sections/" + school.sectionA().id()));
        Map<String, JsonNode> by = byName(view.get("needsAttention"));
        assertThat(by).doesNotContainKeys("Asha", "Deepa");
        assertThat(by.get("Bala").get("reasons").get(0).asText()).isEqualTo("Down from 80.00% in Half-Yearly to 65.00% in Final");
        String chitra = by.get("Chitra").get("reasons").toString();
        assertThat(chitra).contains("Attendance 25.00%, below the minimum of 75%", "Down from 60.00% in Half-Yearly to 50.00% in Final",
                "Below the pass mark in Mathematics in Final");
    }

    @Test
    @DisplayName("the principal opens any class; another school gets nothing")
    void principalAndWall() throws Exception {
        assertThat(body(principal, get("/api/v1/performance/sections")).size()).as("every class").isEqualTo(2);
        assertThat(body(principal, get("/api/v1/performance/sections/" + school.sectionA().id())).get("students").size()).isEqualTo(4);
        assertThat(send(otherPrincipal, get("/api/v1/performance/sections/" + school.sectionA().id())).getStatus()).isEqualTo(404);
    }

    // =====================================================================

    private Map<String, JsonNode> byName(JsonNode rows) {
        Map<String, JsonNode> by = new HashMap<>();
        rows.forEach(r -> by.put(r.get("name").asText().split(" ")[0], r));
        return by;
    }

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

    private SubjectResponse subject(String name, String code) {
        SubjectResponse s = fixture.as(school, () -> academics.createSubject(new SubjectRequest(name, code, SubjectType.CORE)));
        fixture.run(school, () -> academics.addSubjectToClass(school.grade().id(), new ClassSubjectRequest(s.id(), 100, 40, false)));
        return s;
    }

    private ExamResponse exam(String name, LocalDate on) {
        return fixture.as(school, () -> exams.create(new ExamRequest(name, ExamType.MIDTERM, new BigDecimal("100"), on, on)));
    }

    private ExamScheduleResponse paper(ExamResponse exam, SubjectResponse subject) {
        return fixture.as(school, () -> exams.addSchedule(exam.id(), new ExamScheduleRequest(
                school.grade().id(), subject.id(), exam.startDate(), null, null, new BigDecimal("100"), new BigDecimal("40"), null)));
    }

    private void save(ExamScheduleResponse paper, MarkEntry... entries) {
        fixture.run(school, () -> marks.save(new SaveMarksRequest(paper.id(), List.of(entries)), school.sectionA().id()));
    }

    private static MarkEntry mark(StudentRef who, String score) {
        return new MarkEntry(who.uuid(), new BigDecimal(score), false, null);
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
