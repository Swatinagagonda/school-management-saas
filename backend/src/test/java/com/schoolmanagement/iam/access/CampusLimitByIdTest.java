package com.schoolmanagement.iam.access;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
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

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * The campus limit, by id (owner, 2026-12-02): an admin of campus A asks for a campus B record by its id, and tries
 * to change or remove it. Every answer is "not found" and the record is unchanged. Classes, sections and holidays
 * belong to Settings, which a branch admin can never have: they are refused outright, and also unchanged.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Campus limit: campus B records by id")
class CampusLimitByIdTest {

    @Autowired private ApplicationContext context;
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AdminAccessService access;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate tx;

    private SchoolRef school;
    private Long branchAdmin;
    private StudentRef studentB;
    private Long staffB;
    private final UUID enquiry = UUID.randomUUID();
    private final UUID invoice = UUID.randomUUID();
    private final UUID payment = UUID.randomUUID();
    private final UUID expense = UUID.randomUUID();
    private final UUID concession = UUID.randomUUID();
    private final UUID structure = UUID.randomUUID();
    private final UUID slot = UUID.randomUUID();
    private final UUID holiday = UUID.randomUUID();
    private final UUID entry = UUID.randomUUID();
    private final UUID studentLeave = UUID.randomUUID();
    private final UUID staffLeave = UUID.randomUUID();
    private final UUID slip = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        PortalFixture fixture = new PortalFixture(context);
        school = fixture.school("Branch by id");
        branchAdmin = fixture.accountWithRoles(school, roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
        jdbc.update("UPDATE users SET must_change_password = FALSE WHERE id = ?", branchAdmin);
        UUID a = campus("North");
        UUID b = campus("South");
        studentB = fixture.enrolled(school, "Bina", school.sectionA());
        Long teacherB = fixture.teacher(school, "Bela");
        as(() -> {
            Long campusB = jdbc.queryForObject("SELECT id FROM campuses WHERE uuid = ?", Long.class, b);
            Long session = jdbc.queryForObject("SELECT id FROM academic_sessions WHERE school_id = ? ORDER BY is_current DESC, id LIMIT 1",
                    Long.class, school.id());
            Long classB = jdbc.queryForObject("SELECT id FROM school_classes WHERE uuid = ?", Long.class, school.grade().id());
            Long sectionB = jdbc.queryForObject("SELECT id FROM sections WHERE uuid = ?", Long.class, school.sectionA().id());
            jdbc.update("UPDATE school_classes SET campus_id = ? WHERE id = ?", campusB, classB);
            jdbc.update("UPDATE students SET campus_id = ? WHERE id = ?", campusB, studentB.id());
            jdbc.update("UPDATE staff SET campus_id = ? WHERE user_id = ?", campusB, teacherB);
            staffB = jdbc.queryForObject("SELECT id FROM staff WHERE user_id = ?", Long.class, teacherB);
            Long sid = school.id();

            jdbc.update("""
                    INSERT INTO admission_enquiries (uuid, school_id, campus_id, enquiry_number, status, source, child_first_name,
                        child_last_name, parent_first_name, parent_last_name, relationship, phone, status_changed_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'NEW', 'WALK_IN', 'Child', 'B', 'Parent', 'B', 'FATHER', '9876543210', NOW(), NOW(), NOW())""",
                    enquiry, sid, campusB, "ENQ-B-" + sid);
            jdbc.update("""
                    INSERT INTO invoices (uuid, school_id, student_id, session_id, invoice_number, billing_period, issue_date, due_date,
                        gross_amount, net_amount, balance_amount, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, '2026-11', DATE '2026-11-01', DATE '2026-11-10', 1000, 1000, 1000, 'OVERDUE', NOW(), NOW())""",
                    invoice, sid, studentB.id(), session, "INV-B-" + sid);
            jdbc.update("""
                    INSERT INTO payments (uuid, school_id, student_id, receipt_number, amount, method, payment_date, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 500, 'CASH', CURRENT_DATE, 'COMPLETED', NOW(), NOW())""",
                    payment, sid, studentB.id(), "RCP-B-" + sid);
            jdbc.update("""
                    INSERT INTO expenses (uuid, school_id, campus_id, category, description, amount, expense_date, created_at, updated_at)
                    VALUES (?, ?, ?, 'SUPPLIES', 'Chalk South', 90, CURRENT_DATE, NOW(), NOW())""", expense, sid, campusB);
            jdbc.update("""
                    INSERT INTO student_concessions (uuid, school_id, student_id, session_id, concession_type, value, reason, valid_from,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'FIXED', 100, 'Sibling', DATE '2026-04-01', NOW(), NOW())""",
                    concession, sid, studentB.id(), session);
            jdbc.update("""
                    INSERT INTO fee_structures (uuid, school_id, session_id, class_id, campus_id, name, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, 'South fees', NOW(), NOW())""", structure, sid, session, classB, campusB);
            jdbc.update("""
                    INSERT INTO period_slots (uuid, school_id, campus_id, period_number, start_time, end_time, is_break, created_at, updated_at)
                    VALUES (?, ?, ?, 9, '15:00', '15:40', FALSE, NOW(), NOW())""", slot, sid, campusB);
            jdbc.update("""
                    INSERT INTO holidays (uuid, school_id, campus_id, holiday_date, name, created_at, updated_at)
                    VALUES (?, ?, ?, DATE '2026-08-20', 'South Fair', NOW(), NOW())""", holiday, sid, campusB);
            Long subject = jdbc.queryForObject("""
                    INSERT INTO subjects (uuid, school_id, name, code, created_at, updated_at)
                    VALUES (gen_random_uuid(), ?, 'Probe Science', ?, NOW(), NOW()) RETURNING id""", Long.class, sid, "PSC" + sid);
            Long slotId = jdbc.queryForObject("SELECT id FROM period_slots WHERE uuid = ?", Long.class, slot);
            jdbc.update("""
                    INSERT INTO timetable_entries (uuid, school_id, session_id, section_id, day_of_week, period_slot_id, subject_id,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, 1, ?, ?, NOW(), NOW())""", entry, sid, session, sectionB, slotId, subject);
            jdbc.update("""
                    INSERT INTO leave_requests (uuid, school_id, kind, student_id, leave_type, from_date, to_date, days, reason, status,
                        created_at, updated_at)
                    VALUES (?, ?, 'STUDENT', ?, 'SICK', DATE '2026-12-10', DATE '2026-12-11', 2, 'Fever', 'REQUESTED', NOW(), NOW())""",
                    studentLeave, sid, studentB.id());
            jdbc.update("""
                    INSERT INTO leave_requests (uuid, school_id, kind, staff_id, leave_type, from_date, to_date, days, reason, status,
                        created_at, updated_at)
                    VALUES (?, ?, 'STAFF', ?, 'CASUAL', DATE '2026-12-10', DATE '2026-12-10', 1, 'Family', 'REQUESTED', NOW(), NOW())""",
                    staffLeave, sid, staffB);
            jdbc.update("""
                    INSERT INTO salary_slips (uuid, school_id, staff_id, slip_number, pay_period, day_basis, lates_per_day_cut, basis_days,
                        basic_salary, net_pay, generated_at, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, '2026-11', 'WORKING_DAYS', 3, 26, 1000, 1000, NOW(), 'DRAFT', NOW(), NOW())""",
                    slip, sid, staffB, "SAL-B-" + sid);
            return null;
        });

        UUID adminUuid = as(() -> userRepository.findById(branchAdmin).orElseThrow().getUuid());
        EnumSet<AdminFeature> all = EnumSet.copyOf(AdminFeature.everything());
        all.removeAll(AdminFeature.WHOLE_SCHOOL);
        TenantContext.runAs(school.id(), () -> access.change(adminUuid, all, a));
        TenantContext.clear();
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("an enquiry of campus B: not found to open or to move on, and its status is unchanged")
    void enquiry() throws Exception {
        notFound(get("/api/v1/enquiries/" + enquiry));
        notFound(post("/api/v1/enquiries/" + enquiry + "/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CONTACTED\"}"));
        assertThat(value("SELECT status FROM admission_enquiries WHERE uuid = ?", enquiry)).isEqualTo("NEW");
    }

    @Test
    @DisplayName("a fee bill, payment and concession of campus B: not found to open, void, waive, reverse or remove; all unchanged")
    void feesById() throws Exception {
        notFound(get("/api/v1/fees/invoices/" + invoice));
        notFound(post("/api/v1/fees/invoices/" + invoice + "/void").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Probe\"}"));
        notFound(post("/api/v1/fees/invoices/" + invoice + "/waive-fine").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Probe\"}"));
        notFound(get("/api/v1/finance/payments/" + payment));
        notFound(post("/api/v1/finance/payments/" + payment + "/reverse").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Probe\"}"));
        notFound(delete("/api/v1/fees/concessions/" + concession));
        assertThat(value("SELECT status FROM invoices WHERE uuid = ?", invoice)).isEqualTo("OVERDUE");
        assertThat(value("SELECT status FROM payments WHERE uuid = ?", payment)).isEqualTo("COMPLETED");
        assertThat(value("SELECT COUNT(*)::text FROM student_concessions WHERE uuid = ?", concession)).isEqualTo("1");
    }

    @Test
    @DisplayName("an expense and a fee structure of campus B: not found to change or remove; both unchanged")
    void expenseAndStructure() throws Exception {
        notFound(put("/api/v1/finance/expenses/" + expense).contentType(MediaType.APPLICATION_JSON).content("""
                {"category":"SUPPLIES","description":"Changed","amount":1,"expenseDate":"%s","paymentMethod":"CASH"}"""
                .formatted(LocalDate.now())));
        notFound(delete("/api/v1/finance/expenses/" + expense));
        notFound(delete("/api/v1/fees/structures/" + structure));
        assertThat(value("SELECT description FROM expenses WHERE uuid = ?", expense)).isEqualTo("Chalk South");
        assertThat(value("SELECT COUNT(*)::text FROM fee_structures WHERE uuid = ?", structure)).isEqualTo("1");
    }

    @Test
    @DisplayName("a period timing and a timetable entry of campus B: not found to change or remove; both unchanged")
    void timetableById() throws Exception {
        notFound(put("/api/v1/timetable/period-slots/" + slot).contentType(MediaType.APPLICATION_JSON)
                .content("{\"periodNumber\":8,\"startTime\":\"14:00\",\"endTime\":\"14:40\",\"breakSlot\":false}"));
        notFound(delete("/api/v1/timetable/period-slots/" + slot));
        notFound(delete("/api/v1/timetable/entries/" + entry));
        assertThat(value("SELECT period_number::text FROM period_slots WHERE uuid = ?", slot)).isEqualTo("9");
        assertThat(value("SELECT COUNT(*)::text FROM timetable_entries WHERE uuid = ?", entry)).isEqualTo("1");
    }

    @Test
    @DisplayName("a student's and a staff member's leave of campus B: not found to open, approve or reject; still waiting")
    void leaveById() throws Exception {
        notFound(get("/api/v1/leave/students/" + studentLeave));
        notFound(post("/api/v1/leave/students/" + studentLeave + "/approve"));
        notFound(post("/api/v1/leave/students/" + studentLeave + "/reject").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Probe\"}"));
        notFound(get("/api/v1/leave/requests/" + staffLeave));
        notFound(post("/api/v1/leave/requests/" + staffLeave + "/approve"));
        assertThat(value("SELECT status FROM leave_requests WHERE uuid = ?", studentLeave)).isEqualTo("REQUESTED");
        assertThat(value("SELECT status FROM leave_requests WHERE uuid = ?", staffLeave)).isEqualTo("REQUESTED");
    }

    @Test
    @DisplayName("a salary slip of campus B: not found to open, print, issue or delete; still a draft")
    void salarySlipById() throws Exception {
        notFound(get("/api/v1/payroll/slips/" + slip));
        notFound(get("/api/v1/payroll/slips/" + slip + "/print"));
        notFound(post("/api/v1/payroll/slips/" + slip + "/issue"));
        notFound(delete("/api/v1/payroll/slips/" + slip));
        assertThat(value("SELECT status FROM salary_slips WHERE uuid = ?", slip)).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("a full edit of a campus B student and of a campus B staff member: not found, and both unchanged")
    void fullEdits() throws Exception {
        notFound(put("/api/v1/students/" + studentB.uuid()).contentType(MediaType.APPLICATION_JSON).content("""
                {"firstName":"Changed","lastName":"Pupil","dateOfBirth":"2015-01-01","gender":"OTHER",
                 "admissionDate":"2024-04-01","guardians":[]}"""));
        UUID staffUuid = as(() -> jdbc.queryForObject("SELECT uuid FROM staff WHERE id = ?", UUID.class, staffB));
        notFound(put("/api/v1/staff/" + staffUuid).contentType(MediaType.APPLICATION_JSON).content("""
                {"firstName":"Changed","lastName":"Teacher","gender":"FEMALE","phone":"+923001234567","designation":"Teacher",
                 "staffType":"TEACHING","joiningDate":"2020-04-01"}"""));
        assertThat(value("SELECT first_name FROM students WHERE uuid = ?", studentB.uuid())).isEqualTo("Bina");
        assertThat(value("SELECT first_name FROM staff WHERE uuid = ?", staffUuid)).isEqualTo("Bela");
    }

    @Test
    @DisplayName("a class, section or holiday of campus B: a branch admin never manages them (Settings), and they are unchanged")
    void settingsRecords() throws Exception {
        assertThat(status(put("/api/v1/academics/classes/" + school.grade().id()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Changed\",\"numericLevel\":5}"))).isIn(403, 404);
        assertThat(status(delete("/api/v1/academics/classes/" + school.grade().id()))).isIn(403, 404);
        assertThat(status(put("/api/v1/academics/sections/" + school.sectionA().id()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Z\"}"))).isIn(403, 404);
        assertThat(status(delete("/api/v1/academics/sections/" + school.sectionA().id()))).isIn(403, 404);
        assertThat(status(delete("/api/v1/attendance/holidays/" + holiday))).isIn(403, 404);
        assertThat(value("SELECT name FROM school_classes WHERE uuid = ?", school.grade().id())).isNotEqualTo("Changed");
        assertThat(value("SELECT COUNT(*)::text FROM holidays WHERE uuid = ?", holiday)).isEqualTo("1");
    }

    // =====================================================================

    private void notFound(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse reply = mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token())).andReturn().getResponse();
        assertThat(reply.getStatus()).as(reply.getContentAsString()).isEqualTo(404);
    }

    private int status(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token())).andReturn().getResponse().getStatus();
    }

    /** Read as nobody in particular: the whole school, no campus limit. */
    private String value(String sql, UUID id) {
        return as(() -> jdbc.queryForObject(sql, String.class, id));
    }

    private UUID campus(String name) {
        UUID id = UUID.randomUUID();
        as(() -> jdbc.update("""
                INSERT INTO campuses (uuid, school_id, name, code, is_primary, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, FALSE, TRUE, NOW(), NOW())""",
                id, school.id(), name, (name + id.toString().substring(0, 6)).toUpperCase()));
        return id;
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(school.id(), () -> tx.execute(s -> action.get()));
    }

    private String token() {
        User user = as(() -> userRepository.findById(branchAdmin).orElseThrow());
        return "Bearer " + jwtService.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }
}
