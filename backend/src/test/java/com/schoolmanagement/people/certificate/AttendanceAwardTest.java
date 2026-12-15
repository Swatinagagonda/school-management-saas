package com.schoolmanagement.people.certificate;

import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 100% Attendance from the attendance records (owner, 2026-12-15, step C3). Read only: the office ticks and confirms.
 * The week used: Mon 01-06-2026 to Sat 06-06-2026, Wednesday 03-06 a holiday, so five school days.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Student certificates: 100% Attendance from the register")
class AttendanceAwardTest {

    private static final String CERTS = "/api/v1/certificates";
    private static final String FROM = "2026-06-01";
    private static final String TO = "2026-06-06";
    private static final List<String> MARKED = List.of("2026-06-01", "2026-06-02", "2026-06-04", "2026-06-05", "2026-06-06");

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private PortalFixture fixture;
    private SchoolRef schoolA;
    private SchoolRef schoolB;
    private Long principalA;
    private Long principalB;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        fixture = new PortalFixture(context);
        schoolA = fixture.school("Attendance A");
        schoolB = fixture.school("Attendance B");
        principalA = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        principalB = ready(fixture.accountWithRoles(schoolB, roleRepository.findSystemRoleByCode("PRINCIPAL").orElseThrow()));
        fixture.run(schoolA, () -> jdbc.update("""
                INSERT INTO holidays (uuid, school_id, holiday_date, name, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, DATE '2026-06-03', 'Founders Day', NOW(), NOW())""", schoolA.id()));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("Present and Late count; Absent, Half day, Excused and a day off the register break 100%; N of M school days")
    void whoHasFullAttendance() throws Exception {
        StudentRef full = everyDay("Asha", "PRESENT");
        StudentRef late = everyDay("Bala", "PRESENT");
        mark(late, schoolA.sectionA(), "2026-06-02", "LATE");
        StudentRef absent = everyDay("Chitra", "PRESENT");
        mark(absent, schoolA.sectionA(), "2026-06-04", "ABSENT");
        StudentRef half = everyDay("Deepa", "PRESENT");
        mark(half, schoolA.sectionA(), "2026-06-05", "HALF_DAY");
        StudentRef excused = everyDay("Esha", "PRESENT");
        mark(excused, schoolA.sectionA(), "2026-06-06", "EXCUSED");
        StudentRef missing = fixture.enrolled(schoolA, "Farah", schoolA.sectionA());
        for (String day : MARKED.subList(0, 4)) {
            mark(missing, schoolA.sectionA(), day, "PRESENT");
        }

        JsonNode check = check(principalA, schoolA.sectionA(), FROM, TO);
        assertThat(check.get("schoolDays").asInt()).as("six weekdays less the holiday").isEqualTo(5);
        assertThat(check.get("markedDays").asInt()).isEqualTo(5);
        assertThat(check.get("fewMarked").asBoolean()).isFalse();
        Map<String, JsonNode> by = byName(check);
        assertThat(by.get("Asha").get("standing").asText()).isEqualTo("FULL");
        assertThat(by.get("Asha").get("attended").asInt()).isEqualTo(5);
        assertThat(by.get("Bala").get("standing").asText()).as("Late counts as attending").isEqualTo("FULL");
        assertThat(by.get("Chitra").get("standing").asText()).isEqualTo("NOT_FULL");
        assertThat(by.get("Chitra").get("absent").asInt()).isEqualTo(1);
        assertThat(by.get("Deepa").get("standing").asText()).isEqualTo("NOT_FULL");
        assertThat(by.get("Deepa").get("halfDays").asInt()).isEqualTo(1);
        assertThat(by.get("Esha").get("standing").asText()).isEqualTo("NOT_FULL");
        assertThat(by.get("Esha").get("excused").asInt()).isEqualTo(1);
        assertThat(by.get("Farah").get("standing").asText()).isEqualTo("NOT_FULL");
        assertThat(by.get("Farah").get("notOnRegister").asInt()).isEqualTo(1);

        // Looking never ticks or issues anything.
        assertThat(count()).isZero();
        assertThat(full).isNotNull();
        assertThat(absent).isNotNull();
        assertThat(half).isNotNull();
        assertThat(excused).isNotNull();
    }

    @Test
    @DisplayName("a register marked on far fewer days than the school days is flagged; never marked: nobody is 100%")
    void fewMarkedDays() throws Exception {
        everyDay("Asha", "PRESENT");
        JsonNode twoWeeks = check(principalA, schoolA.sectionA(), FROM, "2026-06-13");
        assertThat(twoWeeks.get("schoolDays").asInt()).as("twelve weekdays less the holiday").isEqualTo(11);
        assertThat(twoWeeks.get("markedDays").asInt()).isEqualTo(5);
        assertThat(twoWeeks.get("fewMarked").asBoolean()).isTrue();

        JsonNode never = check(principalA, schoolA.sectionB(), FROM, TO);
        assertThat(never.get("markedDays").asInt()).isZero();
        fixture.enrolled(schoolA, "Gita", schoolA.sectionB());
        assertThat(byName(check(principalA, schoolA.sectionB(), FROM, TO)).get("Gita").get("standing").asText())
                .isEqualTo("NOT_FULL");
    }

    @Test
    @DisplayName("joined after the period started, or left before it ended: shown, never tickable; former and inactive not listed")
    void joinedLeftAndFormer() throws Exception {
        StudentRef joined = everyDay("Hari", "PRESENT");
        StudentRef left = everyDay("Indu", "PRESENT");
        StudentRef inactive = everyDay("Jaya", "PRESENT");
        StudentRef transferred = everyDay("Kiran", "PRESENT");
        StudentRef graduated = everyDay("Lata", "PRESENT");
        fixture.run(schoolA, () -> {
            jdbc.update("UPDATE students SET admission_date = DATE '2026-06-02' WHERE id = ?", joined.id());
            jdbc.update("UPDATE students SET left_on = DATE '2026-06-04' WHERE id = ?", left.id());
        });
        fixture.setStudentStatus(schoolA, inactive, "INACTIVE");
        fixture.setStudentStatus(schoolA, transferred, "TRANSFERRED");
        fixture.setStudentStatus(schoolA, graduated, "GRADUATED");

        Map<String, JsonNode> by = byName(check(principalA, schoolA.sectionA(), FROM, TO));
        assertThat(by.get("Hari").get("standing").asText()).isEqualTo("JOINED_LATER");
        assertThat(by.get("Indu").get("standing").asText()).isEqualTo("LEFT_EARLIER");
        assertThat(by).doesNotContainKeys("Jaya", "Kiran", "Lata");
        // And the issue refuses them too.
        assertThat(issue(principalA, award(joined)).getStatus()).isEqualTo(422);
    }

    @Test
    @DisplayName("moved class during the period: \"needs review\", never tickable, and the issue refuses it")
    void movedClass() throws Exception {
        StudentRef moved = fixture.enrolled(schoolA, "Mohan", schoolA.sectionA());
        mark(moved, schoolA.sectionB(), "2026-06-01", "PRESENT");
        mark(moved, schoolA.sectionB(), "2026-06-02", "PRESENT");
        for (String day : MARKED.subList(2, 5)) {
            mark(moved, schoolA.sectionA(), day, "PRESENT");
        }
        everyDay("Asha", "PRESENT");
        assertThat(byName(check(principalA, schoolA.sectionA(), FROM, TO)).get("Mohan").get("standing").asText())
                .isEqualTo("NEEDS_REVIEW");
        MockHttpServletResponse refused = issue(principalA, award(moved));
        assertThat(refused.getStatus()).isEqualTo(422);
        assertThat(refused.getContentAsString()).contains("100% attendance");
    }

    @Test
    @DisplayName("issued only for 100%, all or none; once issued the student shows \"already has it\"")
    void issueChecksAndAlreadyHas() throws Exception {
        StudentRef full = everyDay("Asha", "PRESENT");
        StudentRef absent = everyDay("Chitra", "PRESENT");
        mark(absent, schoolA.sectionA(), "2026-06-04", "ABSENT");

        MockHttpServletResponse mixed = issue(principalA, award(full), award(absent));
        assertThat(mixed.getStatus()).isEqualTo(422);
        assertThat(mixed.getContentAsString()).contains("Chitra", "Nothing was issued");
        assertThat(count()).isZero();

        assertThat(issue(principalA, award(full)).getStatus()).isEqualTo(201);
        assertThat(byName(check(principalA, schoolA.sectionA(), FROM, TO)).get("Asha").get("standing").asText())
                .isEqualTo("ALREADY_HAS");
        assertThat(issue(principalA, award(full)).getStatus()).isEqualTo(422);
    }

    @Test
    @DisplayName("the school wall, the campus limit and the switch: another school, another campus or an admin without it gets nothing")
    void wallCampusAndSwitch() throws Exception {
        everyDay("Asha", "PRESENT");
        assertThat(send(principalB, checkUrl(schoolA.sectionA(), FROM, TO)).getStatus()).isEqualTo(404);

        UUID north = campus("North");
        UUID south = campus("South");
        fixture.run(schoolA, () -> jdbc.update(
                "UPDATE school_classes SET campus_id = (SELECT id FROM campuses WHERE uuid = ?) WHERE uuid = ?",
                south, schoolA.grade().id()));
        Long branch = ready(fixture.accountWithRoles(schoolA, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow()));
        UUID branchUuid = tx.execute(s -> userRepository.findById(branch).orElseThrow().getUuid());
        EnumSet<AdminFeature> on = EnumSet.copyOf(AdminFeature.everything());
        on.removeAll(AdminFeature.WHOLE_SCHOOL);
        assertThat(send(branch, checkUrl(schoolA.sectionA(), FROM, TO)).getStatus()).as("switch off").isEqualTo(403);
        on.add(AdminFeature.CERTIFICATES);
        TenantContext.runAs(schoolA.id(), () -> access.change(branchUuid, on, north));
        TenantContext.clear();
        assertThat(send(branch, checkUrl(schoolA.sectionA(), FROM, TO)).getStatus()).as("South's class").isEqualTo(404);
        assertThat(send(principalA, checkUrl(schoolA.sectionA(), FROM, TO)).getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("a period needs both dates, in order, ending by today")
    void periodRules() throws Exception {
        assertThat(send(principalA, checkUrl(schoolA.sectionA(), TO, FROM)).getStatus()).isEqualTo(422);
        assertThat(send(principalA, checkUrl(schoolA.sectionA(), FROM, "2099-01-01")).getStatus()).isEqualTo(422);
        assertThat(send(principalA, get(CERTS + "/attendance-check?sectionId=" + schoolA.sectionA().id() + "&from=" + FROM))
                .getStatus()).isEqualTo(400);
    }

    // =====================================================================

    /** A student in Section A, marked with this status on every marked day of the week. */
    private StudentRef everyDay(String name, String status) {
        StudentRef s = fixture.enrolled(schoolA, name, schoolA.sectionA());
        for (String day : MARKED) {
            mark(s, schoolA.sectionA(), day, status);
        }
        return s;
    }

    private void mark(StudentRef s, SectionResponse section, String day, String status) {
        fixture.run(schoolA, () -> jdbc.update("""
                INSERT INTO attendance_records (uuid, school_id, student_id, section_id, session_id, attendance_date,
                                                status, marked_at, created_at, updated_at)
                VALUES (gen_random_uuid(), ?, ?, (SELECT id FROM sections WHERE uuid = ?),
                        (SELECT id FROM academic_sessions WHERE school_id = ? AND is_current), CAST(? AS DATE), ?,
                        NOW(), NOW(), NOW())
                ON CONFLICT (school_id, student_id, attendance_date) DO UPDATE SET status = EXCLUDED.status,
                        section_id = EXCLUDED.section_id""",
                schoolA.id(), s.id(), section.id(), schoolA.id(), day, status));
    }

    private Long count() {
        return TenantContext.runAs(schoolA.id(), () -> tx.execute(s ->
                jdbc.queryForObject("SELECT COUNT(*) FROM student_certificates", Long.class)));
    }

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        fixture.run(schoolA, () -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, schoolA.id(), name, (name + id.toString().substring(0, 6)).toUpperCase()));
        return id;
    }

    private Map<String, JsonNode> byName(JsonNode check) {
        Map<String, JsonNode> by = new HashMap<>();
        check.get("students").forEach(r -> by.put(r.get("studentName").asText().split(" ")[0], r));
        return by;
    }

    private JsonNode check(Long user, SectionResponse section, String from, String to) throws Exception {
        MockHttpServletResponse reply = send(user, checkUrl(section, from, to));
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(200);
        return json.readTree(reply.getContentAsString());
    }

    private MockHttpServletRequestBuilder checkUrl(SectionResponse section, String from, String to) {
        return get(CERTS + "/attendance-check?sectionId=" + section.id() + "&from=" + from + "&to=" + to);
    }

    private String award(StudentRef student) {
        return "{\"studentId\":\"" + student.uuid() + "\",\"kind\":\"ATTENDANCE_100\",\"periodFrom\":\"" + FROM
                + "\",\"periodTo\":\"" + TO + "\"}";
    }

    private MockHttpServletResponse issue(Long user, String... awards) throws Exception {
        return send(user, post(CERTS).contentType(MediaType.APPLICATION_JSON)
                .content("{\"awards\":[" + String.join(",", awards) + "]}"));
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
