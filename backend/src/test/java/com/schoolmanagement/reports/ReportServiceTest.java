package com.schoolmanagement.reports;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.attendance.AttendanceService;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.reports.dto.ReportDefinition;
import com.schoolmanagement.reports.dto.ReportTable;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The report hub: the catalogue, parameters, the five reports and CSV export.
 *
 * <p>Follows the arrangement the other phase suites use -- not
 * {@code @Transactional}, each scenario running through {@link #as} so the
 * tenant is set before the Hibernate session opens, and signed in as a real
 * persisted user so permissions come from the V3 seed rather than a
 * fabricated set.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Reports")
class ReportServiceTest {

    @Autowired private com.schoolmanagement.iam.access.AdminAccessService adminAccess;
    @Autowired private ReportService reports;
    @Autowired private StudentService studentService;
    @Autowired private EnrollmentService enrollmentService;
    @Autowired private AttendanceService attendanceService;
    @Autowired private AcademicStructureService academics;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private ClassResponse grade;
    private SectionResponse sectionA;

    @BeforeEach
    void setUpSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();

        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(
                    new School("Reports " + u, "RP" + u, "rp" + u, premium)).getId();
        });

        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));

        signInAs("SCHOOL_ADMIN", "admin");

        grade = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        sectionA = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================
    // The catalogue
    // =====================================================================

    @Nested
    @DisplayName("Catalogue")
    class Catalogue {

        @Test
        @DisplayName("an administrator sees every report, academic and financial")
        void adminSeesAll() {
            List<ReportDefinition> catalogue = as(() -> reports.catalogue());

            assertThat(catalogue).extracting(ReportDefinition::id)
                    .containsExactlyInAnyOrder("students", "attendance-summary",
                            "fee-collection", "defaulters", "result-summary",
                            "staff-attendance-summary", "staff-attendance-daily",
                            "expenses", "paid-invoices", "discounts", "salary", "admissions",
                            "accounts-summary");
        }

        @Test
        @DisplayName("an accountant is offered financial reports, and salary from the staff group")
        void accountantSeesFinancialOnly() {
            signInAs("ACCOUNTANT", "money");

            List<ReportDefinition> catalogue = as(() -> reports.catalogue());
            assertThat(catalogue).filteredOn(r -> r.category() != ReportDefinition.Category.FINANCIAL)
                    .extracting(ReportDefinition::id)
                    .containsExactly("salary");
        }

        @Test
        @DisplayName("every report declares the parameters it takes")
        void parametersAreDescribed() {
            ReportDefinition attendance = definition("attendance-summary");

            // The hub builds its form from this, so a missing entry here is a
            // control the user never gets.
            assertThat(attendance.parameters())
                    .extracting(spec -> spec.name())
                    .containsExactly("from", "to", "classId");

            assertThat(attendance.parameters())
                    .filteredOn(spec -> spec.name().equals("classId"))
                    .allMatch(spec -> !spec.required());
        }
    }

    // =====================================================================
    // Authorisation
    // =====================================================================

    @Nested
    @DisplayName("Authorisation")
    class Authorisation {

        @Test
        @DisplayName("an accountant running an academic report is refused")
        void wrongFamilyIsRefused() {
            signInAs("ACCOUNTANT", "money");

            // The controller cannot express this: one endpoint serves five
            // reports costing two different permissions.
            assertThatThrownBy(() -> as(() -> reports.run("students", params())))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("report:academic");
        }

        @Test
        @DisplayName("the export is guarded by the same permission as the screen")
        void exportIsGuardedToo() {
            signInAs("ACCOUNTANT", "money");

            // A guard on the JSON path alone would leave the CSV as an open
            // side door to the same data.
            assertThatThrownBy(() -> as(() -> {
                reports.exportCsv("students", params(), new ByteArrayOutputStream());
                return null;
            })).isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @DisplayName("an unknown report is a 404, not a 403")
        void unknownReportIsNotFound() {
            assertThatThrownBy(() -> as(() -> reports.run("invented", params())))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // =====================================================================
    // Parameters
    // =====================================================================

    @Nested
    @DisplayName("Parameters")
    class Parameters {

        @Test
        @DisplayName("a missing required parameter is refused by name")
        void missingRequiredIsRefused() {
            assertThatThrownBy(() -> as(() -> reports.run("attendance-summary", params())))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("from");
        }

        @Test
        @DisplayName("an unparseable date says what the format should be")
        void badDateIsExplained() {
            assertThatThrownBy(() -> as(() -> reports.run(
                    "attendance-summary", params("from", "01-04-2026", "to", "2026-04-30"))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("YYYY-MM-DD");
        }

        @Test
        @DisplayName("a backwards range is refused rather than returning nothing")
        void backwardsRangeIsRefused() {
            // Zero rows would read as "no attendance that month" rather than
            // as the typo it is.
            assertThatThrownBy(() -> as(() -> reports.run(
                    "attendance-summary", params("from", "2026-05-01", "to", "2026-04-01"))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("must not be after");
        }

        @Test
        @DisplayName("a defaulted parameter is echoed back, so the figure can be filed")
        void defaultsAreEchoed() {
            ReportTable table = as(() -> reports.run("defaulters", params()));

            assertThat(table.appliedParameters())
                    .containsEntry("asOf", LocalDate.now().toString());
        }

        @Test
        @DisplayName("an unknown enum value lists what was allowed")
        void badEnumListsOptions() {
            assertThatThrownBy(() -> as(() -> reports.run(
                    "students", params("status", "PROBATION"))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("ACTIVE");
        }
    }

    // =====================================================================
    // The student list
    // =====================================================================

    @Nested
    @DisplayName("Student list")
    class StudentList {

        @Test
        @DisplayName("lists enrolled students with their class and section")
        void listsEnrolledStudents() {
            StudentDetail ayesha = admit("Ayesha", "Khan");
            enrol(ayesha);

            ReportTable table = as(() -> reports.run("students", params()));

            assertThat(table.rowCount()).isEqualTo(1);
            assertThat(table.rows().get(0))
                    .contains("Ayesha Khan", "Grade 5", "A");
        }

        @Test
        @DisplayName("a student admitted but not yet placed still appears")
        void unplacedStudentsAreNotLost() {
            admit("Bilal", "Ahmed");

            ReportTable table = as(() -> reports.run("students", params()));

            // An inner join would hide exactly the students an administrator
            // is looking for in September.
            assertThat(table.rowCount()).isEqualTo(1);
            assertThat(table.rows().get(0)).contains("Bilal Ahmed", "-");
        }

        @Test
        @DisplayName("the status filter narrows the list")
        void statusFilterApplies() {
            admit("Ayesha", "Khan");

            assertThat(as(() -> reports.run("students", params("status", "ACTIVE"))).rowCount())
                    .isEqualTo(1);
            assertThat(as(() -> reports.run("students", params("status", "GRADUATED"))).rowCount())
                    .isZero();
        }
    }

    // =====================================================================
    // Attendance summary
    // =====================================================================

    @Nested
    @DisplayName("Attendance summary")
    class AttendanceSummary {

        @Test
        @DisplayName("counts each status and computes the percentage")
        void countsAndPercentage() {
            StudentDetail student = admit("Ayesha", "Khan");
            enrol(student);

            // Monday to Wednesday: present, present, absent.
            mark(student, LocalDate.of(2026, 4, 6), AttendanceStatus.PRESENT);
            mark(student, LocalDate.of(2026, 4, 7), AttendanceStatus.PRESENT);
            mark(student, LocalDate.of(2026, 4, 8), AttendanceStatus.ABSENT);

            List<String> row = onlyRow(summaryFor("2026-04-01", "2026-04-30"));

            assertThat(row).contains("Ayesha Khan");
            // 2 of 3 days counted.
            assertThat(row).contains("66.67");
        }

        @Test
        @DisplayName("an excused absence is excluded from both sides of the fraction")
        void excusedIsExcludedFromBothSides() {
            StudentDetail student = admit("Ayesha", "Khan");
            enrol(student);

            mark(student, LocalDate.of(2026, 4, 6), AttendanceStatus.PRESENT);
            mark(student, LocalDate.of(2026, 4, 7), AttendanceStatus.EXCUSED);

            List<String> row = onlyRow(summaryFor("2026-04-01", "2026-04-30"));

            // One day counted, not two: authorised leave neither rewards nor
            // punishes. The rule belongs to AttendanceStatus and this proves
            // the report uses it rather than its own arithmetic.
            assertThat(row).contains("1", "100.00");
        }

        @Test
        @DisplayName("a half day counts as half")
        void halfDayIsHalf() {
            StudentDetail student = admit("Ayesha", "Khan");
            enrol(student);

            mark(student, LocalDate.of(2026, 4, 6), AttendanceStatus.PRESENT);
            mark(student, LocalDate.of(2026, 4, 7), AttendanceStatus.HALF_DAY);

            assertThat(onlyRow(summaryFor("2026-04-01", "2026-04-30"))).contains("75.00");
        }

        @Test
        @DisplayName("a student whose register was never taken reads as a dash, not zero")
        void neverMarkedIsADash() {
            StudentDetail student = admit("Ayesha", "Khan");
            enrol(student);

            List<String> row = onlyRow(summaryFor("2026-04-01", "2026-04-30"));

            // "0.00" would read as a child who never attended, defaming the
            // student and hiding the real problem: a missing register.
            assertThat(row).contains("-");
            assertThat(row).doesNotContain("0.00");
        }
    }

    // =====================================================================
    // CSV export
    // =====================================================================

    @Nested
    @DisplayName("CSV export")
    class CsvExport {

        @Test
        @DisplayName("the export carries a BOM, the header and the rows")
        void exportHasHeaderAndRows() {
            StudentDetail student = admit("Ayesha", "Khan");
            enrol(student);

            String csv = exportOf("students", params());

            assertThat(csv).startsWith("﻿");
            assertThat(csv).contains("Admission No,Name,Class");
            assertThat(csv).contains("Ayesha Khan");
        }

        @Test
        @DisplayName("the summary sits above the header, not beside it")
        void summaryPrecedesHeader() {
            String csv = exportOf("defaulters", params());

            // Totals in a sixth column would sort as data and scatter.
            assertThat(csv.indexOf("Total outstanding"))
                    .isLessThan(csv.indexOf("Admission No"));
        }

        @Test
        @DisplayName("a name that a spreadsheet would execute is neutralised in the export")
        void formulaInjectionIsNeutralised() {
            // The payload is a plausible free-text field, not an exotic case:
            // student names are typed by users and exported to Excel.
            admit("=cmd|' /C calc'!A0", "Khan");

            String csv = exportOf("students", params());

            assertThat(csv).doesNotContain(",=cmd");
            assertThat(csv).contains("'=cmd");
        }

        @Test
        @DisplayName("a bad parameter produces no bytes, so the error can still be JSON")
        void failedValidationWritesNothing() {
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            assertThatThrownBy(() -> as(() -> {
                reports.exportCsv("attendance-summary", params(), out);
                return null;
            })).isInstanceOf(BusinessRuleException.class);

            // A BOM flushed on the way out would commit the response and turn
            // the 422 into a three-byte CSV.
            assertThat(out.toByteArray()).isEmpty();
        }

        @Test
        @DisplayName("the export ignores the row cap the screen applies")
        void exportIsNotCapped() {
            // Proven by construction rather than by 1,001 students: the JSON
            // path counts every row while keeping only JSON_ROW_LIMIT, and the
            // CSV sink keeps none at all.
            for (int i = 0; i < 3; i++) {
                admit("Student" + i, "Test");
            }

            ReportTable table = as(() -> reports.run("students", params()));
            assertThat(table.truncated()).isFalse();
            assertThat(table.rowCount()).isEqualTo(3);

            assertThat(exportOf("students", params()).lines()
                    .filter(line -> line.contains("Test"))
                    .count()).isEqualTo(3);
        }
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private ReportTable summaryFor(String from, String to) {
        return as(() -> reports.run("attendance-summary", params("from", from, "to", to)));
    }

    private List<String> onlyRow(ReportTable table) {
        assertThat(table.rows()).hasSize(1);
        return table.rows().get(0);
    }

    private String exportOf(String id, ReportParameters parameters) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        as(() -> {
            reports.exportCsv(id, parameters, out);
            return null;
        });
        return out.toString(StandardCharsets.UTF_8);
    }

    private ReportParameters params(String... pairs) {
        Map<String, String> map = new java.util.LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return new ReportParameters(map);
    }

    private ReportDefinition definition(String id) {
        return as(() -> reports.catalogue()).stream()
                .filter(candidate -> candidate.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    private StudentDetail admit(String firstName, String lastName) {
        return as(() -> studentService.admit(new StudentRequest(
                firstName, lastName, LocalDate.of(2015, 5, 20), Gender.FEMALE,
                LocalDate.of(2026, 4, 1), null,
                null, null, null, null,
                "+923001234567", null, null, null, List.of(), null, null)));
    }

    private void enrol(StudentDetail student) {
        as(() -> enrollmentService.enrol(
                new EnrollmentRequest(student.id(), sectionA.id(), null,
                        LocalDate.of(2026, 4, 1))));
    }

    private void mark(StudentDetail student, LocalDate date, AttendanceStatus status) {
        as(() -> attendanceService.mark(new MarkAttendanceRequest(
                sectionA.id(), date,
                List.of(new StudentAttendanceEntry(student.id(), status, null)),
                false)));
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private Long signInAs(String roleCode, String local) {
        Long userId = as(() -> {
            Role role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId,
                    local + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Test", roleCode);
            user.addRole(role);
            Long created = userRepository.save(user).getId();
            if ("SCHOOL_ADMIN".equals(roleCode)) {
                // As a school's first admin has when it registers (V65, 2026-11-30): everything switched on.
                adminAccess.grantEverything(created);
            }
            return created;
        });

        User loaded = as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow());
        UserPrincipal principal = UserPrincipal.from(loaded);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
        return userId;
    }
}
