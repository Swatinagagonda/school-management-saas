package com.schoolmanagement.performance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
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
 * Student performance, step P5 (owner, 2026-12-16): the portal shows a family, or the student, only their own
 * progress: attendance and their own marks subject by subject in each published exam. Never a rank, another student's
 * marks or a class average beside the child.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Student performance: the portal, own child only")
class PortalProgressTest {

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;
    @Autowired private AcademicStructureService academics;
    @Autowired private ExamService exams;
    @Autowired private MarksService marks;

    private PortalFixture fixture;
    private SchoolRef school;
    private StudentRef asha;
    private StudentRef bala;
    private Long ashaParent;
    private Long balaParent;
    private Long ashaHerself;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Portal progress");
        asha = fixture.enrolled(school, "Asha", school.sectionA());
        bala = fixture.enrolled(school, "Bala", school.sectionA());
        GuardianRef mother = fixture.guardianOf(school, asha, "Lata");
        fixture.grantPortalAccess(school, mother.linkId());
        ashaParent = ready(fixture.parentAccount(school, mother));
        GuardianRef other = fixture.guardianOf(school, bala, "Usha");
        fixture.grantPortalAccess(school, other.linkId());
        balaParent = ready(fixture.parentAccount(school, other));
        ashaHerself = ready(fixture.studentAccount(school, asha));

        SubjectResponse maths = subject("Mathematics", "MATH");
        SubjectResponse science = subject("Science", "SCI");
        ExamResponse hy = exam("Half-Yearly", LocalDate.of(2026, 9, 1));
        save(paper(hy, maths), mark(asha, "90"), mark(bala, "40"));
        save(paper(hy, science), new MarkEntry(asha.uuid(), null, true, "Ill"), mark(bala, "45"));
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
    @DisplayName("a parent sees their own child's marks subject by subject; never a rank, a class average or another student")
    void parent() throws Exception {
        String own = "/api/v1/portal/children/" + asha.uuid() + "/progress";
        JsonNode p = body(ashaParent, get(own));
        assertThat(p.get("exams").size()).as("the Unit Test is not published").isEqualTo(1);
        JsonNode hy = p.get("exams").get(0);
        assertThat(hy.get("examName").asText()).isEqualTo("Half-Yearly");
        assertThat(hy.get("subjects").get(0).get("subjectName").asText()).isEqualTo("Mathematics");
        assertThat(hy.get("subjects").get(0).get("marks").asText()).startsWith("90");
        assertThat(hy.get("subjects").get(1).get("absent").asBoolean()).isTrue();
        String all = p.toString();
        assertThat(all).doesNotContain("rank", "Rank", "average", "Average", "Bala", "45", "Unit Test");

        // Another family's child: not theirs.
        assertThat(send(balaParent, get(own)).getStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("the student sees only their own progress; staff use the staff pages, not this")
    void student() throws Exception {
        JsonNode p = body(ashaHerself, get("/api/v1/portal/me/progress"));
        assertThat(p.get("exams").get(0).get("subjects").get(0).get("marks").asText()).startsWith("90");
        assertThat(p.toString()).doesNotContain("rank", "average", "Bala");
        Long principal = ready(fixture.accountWithRoles(school,
                context.getBean(com.schoolmanagement.iam.role.RoleRepository.class).findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        assertThat(send(principal, get("/api/v1/portal/me/progress")).getStatus()).isEqualTo(403);
    }

    // =====================================================================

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
