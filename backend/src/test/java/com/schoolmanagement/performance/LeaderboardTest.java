package com.schoolmanagement.performance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.GuardianRef;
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
 * Student leaderboard, step L1 (owner, 2026-12-17): staff only. Each class's top 10 in its latest published exam,
 * ranked exactly as on the results page; ties share a rank; a paper marked Absent means no position, never a zero.
 *
 * <p>Grade 5, Maths and Science. The Final is published; a later Unit Test is not.
 * <pre>
 *   Section A (class teacher Kavya)          Section B (class teacher Ramesh)
 *   Asha    90, 90   90%                      Farah   70, 70   70%
 *   Bala    80, 80   80%   } a tie
 *   Chitra  80, 80   80%   }
 *   Deepa   Absent, 95     no position (not a zero)
 *   Esha    60, 60   60%   (100 in the unpublished Unit Test)
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Student performance: the class leaderboard")
class LeaderboardTest {

    private static final String BOARD = "/api/v1/performance/leaderboard";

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
    private Long kavya;
    private Long ramesh;
    private Long noClass;
    private Long otherPrincipal;
    private StudentRef asha;
    private ExamResponse fin;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        school = fixture.school("Leaderboard");
        other = fixture.school("Leaderboard B");
        principal = ready(fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        otherPrincipal = ready(fixture.accountWithRoles(other, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        kavya = ready(fixture.teacher(school, "Kavya"));
        ramesh = ready(fixture.teacher(school, "Ramesh"));
        noClass = ready(fixture.teacher(school, "Nikhil"));
        fixture.run(school, () -> {
            jdbc.update("UPDATE sections SET class_teacher_id = (SELECT id FROM staff WHERE user_id = ?) WHERE uuid = ?",
                    kavya, school.sectionA().id());
            jdbc.update("UPDATE sections SET class_teacher_id = (SELECT id FROM staff WHERE user_id = ?) WHERE uuid = ?",
                    ramesh, school.sectionB().id());
        });

        asha = fixture.enrolled(school, "Asha", school.sectionA());
        StudentRef bala = fixture.enrolled(school, "Bala", school.sectionA());
        StudentRef chitra = fixture.enrolled(school, "Chitra", school.sectionA());
        StudentRef deepa = fixture.enrolled(school, "Deepa", school.sectionA());
        StudentRef esha = fixture.enrolled(school, "Esha", school.sectionA());
        StudentRef farah = fixture.enrolled(school, "Farah", school.sectionB());

        SubjectResponse maths = subject("Mathematics", "MATH");
        SubjectResponse science = subject("Science", "SCI");
        fin = exam("Final", LocalDate.of(2026, 11, 2));
        ExamScheduleResponse finMaths = paper(fin, maths);
        ExamScheduleResponse finScience = paper(fin, science);
        save(finMaths, mark(asha, "90"), mark(bala, "80"), mark(chitra, "80"), new MarkEntry(deepa.uuid(), null, true, "Ill"), mark(esha, "60"));
        save(finScience, mark(asha, "90"), mark(bala, "80"), mark(chitra, "80"), mark(deepa, "95"), mark(esha, "60"));
        saveB(finMaths, mark(farah, "70"));
        saveB(finScience, mark(farah, "70"));
        fixture.run(school, () -> exams.publish(fin.id()));
        ExamResponse unit = exam("Unit Test", LocalDate.of(2026, 12, 1));
        save(paper(unit, maths), mark(esha, "100"));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("matches the results page: the same ranks and percentages, ties sharing a rank, from the latest published exam")
    void matchesResultsPage() throws Exception {
        JsonNode board = boardFor(body(principal, get(BOARD)), school.sectionA().id().toString());
        assertThat(board.get("examName").asText()).as("the unpublished Unit Test is not used").isEqualTo("Final");

        JsonNode page = body(principal, get("/api/v1/results/exams/" + fin.id() + "/sections/" + school.sectionA().id()));
        Map<String, String> pageRanks = new HashMap<>();
        page.get("results").forEach(r -> {
            if (r.hasNonNull("sectionRank")) {
                pageRanks.put(r.get("studentId").asText(), r.get("sectionRank").asInt() + " " + r.get("percentage").asText());
            }
        });
        Map<String, String> boardRanks = new HashMap<>();
        board.get("top").forEach(e -> boardRanks.put(e.get("studentId").asText(), e.get("rank").asInt() + " " + e.get("percentage").asText()));
        assertThat(boardRanks).isEqualTo(pageRanks);

        assertThat(names(board)).containsExactly("Asha", "Bala", "Chitra", "Esha");
        assertThat(board.get("top").get(1).get("rank").asInt()).isEqualTo(board.get("top").get(2).get("rank").asInt());
        assertThat(new BigDecimal(board.get("top").get(0).get("percentage").asText())).isEqualByComparingTo("90");
    }

    @Test
    @DisplayName("a paper marked Absent is never a zero: no position, counted as not placed")
    void absentIsNotZero() throws Exception {
        JsonNode board = boardFor(body(principal, get(BOARD)), school.sectionA().id().toString());
        assertThat(names(board)).doesNotContain("Deepa");
        assertThat(board.get("notPlaced").asInt()).isEqualTo(1);
        assertThat(board.get("top").get(board.get("top").size() - 1).get("percentage").asText())
                .as("the lowest placed is Esha at 60, not a zero").startsWith("60");
    }

    @Test
    @DisplayName("the principal sees every class; a class teacher only their own; another teacher nothing; another school nothing")
    void whoSeesWhat() throws Exception {
        assertThat(body(principal, get(BOARD))).hasSize(2);
        JsonNode mine = body(kavya, get(BOARD));
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("sectionId").asText()).isEqualTo(school.sectionA().id().toString());
        JsonNode his = body(ramesh, get(BOARD));
        assertThat(his).hasSize(1);
        assertThat(names(his.get(0))).containsExactly("Farah");
        assertThat(body(noClass, get(BOARD))).isEmpty();
        assertThat(body(otherPrincipal, get(BOARD)).toString()).doesNotContain("Asha", "Farah");
    }

    @Test
    @DisplayName("nothing in the portal: a parent and a student are refused, and their progress shows no rank")
    void notInPortal() throws Exception {
        GuardianRef mother = fixture.guardianOf(school, asha, "Lata");
        fixture.grantPortalAccess(school, mother.linkId());
        Long parent = ready(fixture.parentAccount(school, mother));
        Long student = ready(fixture.studentAccount(school, asha));
        assertThat(send(parent, get(BOARD)).getStatus()).isEqualTo(403);
        assertThat(send(student, get(BOARD)).getStatus()).isEqualTo(403);
        String progress = body(parent, get("/api/v1/portal/children/" + asha.uuid() + "/progress")).toString();
        assertThat(progress).doesNotContainIgnoringCase("rank").doesNotContain("Bala", "Chitra", "leaderboard");
    }

    // =====================================================================

    private static JsonNode boardFor(JsonNode boards, String sectionId) {
        for (JsonNode b : boards) {
            if (b.get("sectionId").asText().equals(sectionId)) {
                return b;
            }
        }
        throw new AssertionError("no board for " + sectionId);
    }

    private static List<String> names(JsonNode board) {
        List<String> names = new java.util.ArrayList<>();
        board.get("top").forEach(e -> names.add(e.get("name").asText().split(" ")[0]));
        return names;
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

    private void saveB(ExamScheduleResponse paper, MarkEntry... entries) {
        fixture.run(school, () -> marks.save(new SaveMarksRequest(paper.id(), List.of(entries)), school.sectionB().id()));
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
