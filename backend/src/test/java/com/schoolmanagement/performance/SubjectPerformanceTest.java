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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Student performance, step P4 (owner, 2026-12-16): one subject in one class, for the teacher who teaches it there,
 * or the principal. Only that subject; no overall figures; Absent left out of the average, never a fail; only
 * published exams.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Student performance: a subject teacher's own subject")
class SubjectPerformanceTest {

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
    private Long principal;
    private Long mathsTeacher;
    private Long scienceTeacher;
    private SubjectResponse maths;
    private SubjectResponse science;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Subject performance");
        principal = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        mathsTeacher = ready(fixture.teacher(school, "Meena"));
        scienceTeacher = ready(fixture.teacher(school, "Sunil"));
        StudentRef asha = fixture.enrolled(school, "Asha", school.sectionA());
        StudentRef bala = fixture.enrolled(school, "Bala", school.sectionA());
        StudentRef chitra = fixture.enrolled(school, "Chitra", school.sectionA());
        maths = subject("Mathematics", "MATH");
        science = subject("Science", "SCI");
        assign(mathsTeacher, maths);
        assign(scienceTeacher, science);

        ExamResponse hy = exam("Half-Yearly", LocalDate.of(2026, 9, 1));
        save(paper(hy, maths), mark(asha, "90"), mark(bala, "30"), new MarkEntry(chitra.uuid(), null, true, "Ill"));
        save(paper(hy, science), mark(asha, "50"), mark(bala, "60"), mark(chitra, "70"));
        fixture.run(school, () -> exams.publish(hy.id()));
        ExamResponse unit = exam("Unit Test", LocalDate.of(2026, 10, 5));
        save(paper(unit, maths), mark(asha, "5"));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("their own subject only: each student's mark, the class average without the absent paper; no other subject, no overall")
    void ownSubject() throws Exception {
        JsonNode mine = body(mathsTeacher, get("/api/v1/performance/subjects"));
        assertThat(mine.size()).isEqualTo(1);
        assertThat(mine.get(0).get("subjectName").asText()).isEqualTo("Mathematics");

        JsonNode view = body(mathsTeacher, get(url(maths)));
        assertThat(view.get("exams").size()).as("the Unit Test is not published").isEqualTo(1);
        JsonNode hy = view.get("exams").get(0);
        assertThat(new BigDecimal(hy.get("average").asText())).as("(90 + 30) / 2: Chitra absent, not a zero").isEqualByComparingTo("60");
        assertThat(hy.get("marked").asInt()).isEqualTo(2);
        assertThat(hy.get("absent").asInt()).isEqualTo(1);
        JsonNode students = view.get("students");
        assertThat(students.size()).isEqualTo(3);
        JsonNode bala = students.get(1).get("marks").get(0);
        assertThat(bala.get("passed").asBoolean()).as("30 of 100, pass 40").isFalse();
        JsonNode chitra = students.get(2).get("marks").get(0);
        assertThat(chitra.get("absent").asBoolean()).isTrue();
        assertThat(chitra.path("passed").isMissingNode() || chitra.get("passed").isNull()).as("Absent is not a fail").isTrue();
        assertThat(view.toString()).doesNotContain("Science", "percentage", "Unit Test", "rank");
    }

    @Test
    @DisplayName("another teacher's subject is refused; the principal may open any")
    void refused() throws Exception {
        assertThat(send(mathsTeacher, get(url(science))).getStatus()).isEqualTo(403);
        assertThat(send(scienceTeacher, get(url(maths))).getStatus()).isEqualTo(403);
        assertThat(body(principal, get(url(science))).get("subjectName").asText()).isEqualTo("Science");
    }

    // =====================================================================

    private String url(SubjectResponse subject) {
        return "/api/v1/performance/sections/" + school.sectionA().id() + "/subjects/" + subject.id();
    }

    private void assign(Long teacherUser, SubjectResponse subject) {
        fixture.run(school, () -> jdbc.update("""
                INSERT INTO teacher_assignments (uuid, school_id, staff_id, section_id, subject_id, session_id, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, (SELECT id FROM staff WHERE user_id = ?), (SELECT id FROM sections WHERE uuid = ?),
                        (SELECT id FROM subjects WHERE uuid = ?), (SELECT id FROM academic_sessions WHERE school_id = ? AND is_current),
                        NOW(), NOW())""",
                school.id(), teacherUser, school.sectionA().id(), subject.id(), school.id()));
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
