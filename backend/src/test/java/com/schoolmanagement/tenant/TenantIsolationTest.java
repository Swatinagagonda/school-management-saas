package com.schoolmanagement.tenant;

import com.schoolmanagement.academics.subject.Subject;
import com.schoolmanagement.academics.subject.SubjectRepository;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.exams.Exam;
import com.schoolmanagement.communication.Notice;
import com.schoolmanagement.communication.NoticeAudience;
import com.schoolmanagement.communication.NoticeRepository;
import com.schoolmanagement.communication.Notification;
import com.schoolmanagement.communication.NotificationRepository;
import com.schoolmanagement.communication.NotificationType;
import com.schoolmanagement.timetable.PeriodSlot;
import com.schoolmanagement.timetable.PeriodSlotRepository;
import com.schoolmanagement.timetable.TimetableEntry;
import com.schoolmanagement.timetable.TimetableEntryRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.exams.ExamRepository;
import com.schoolmanagement.exams.ExamResult;
import com.schoolmanagement.exams.ExamResultRepository;
import com.schoolmanagement.exams.ExamSchedule;
import com.schoolmanagement.exams.ExamScheduleRepository;
import com.schoolmanagement.exams.ExamType;
import com.schoolmanagement.exams.GradeBand;
import com.schoolmanagement.exams.GradeBandRepository;
import com.schoolmanagement.finance.FeeHead;
import com.schoolmanagement.finance.FeeHeadRepository;
import com.schoolmanagement.finance.FeeHeadType;
import com.schoolmanagement.finance.Invoice;
import com.schoolmanagement.finance.InvoiceItem;
import com.schoolmanagement.finance.InvoiceRepository;
import com.schoolmanagement.finance.Payment;
import com.schoolmanagement.finance.PaymentAllocation;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentRepository;
import com.schoolmanagement.attendance.AttendanceRecord;
import com.schoolmanagement.attendance.AttendanceRecordRepository;
import com.schoolmanagement.attendance.AttendanceSettings;
import com.schoolmanagement.attendance.AttendanceSettingsRepository;
import com.schoolmanagement.attendance.AttendanceStatus;
import com.schoolmanagement.attendance.Holiday;
import com.schoolmanagement.attendance.HolidayRepository;
import com.schoolmanagement.attendance.HolidayType;
import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.schoolclass.SchoolClassRepository;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.section.SectionRepository;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.guardian.Guardian;
import com.schoolmanagement.people.guardian.GuardianRepository;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.StudentGuardian;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * School A actively attacking School B.
 *
 * <p>This is the suite that makes the tenancy claim real. Requirement TEN-5 is
 * not "designed" -- it is proven on every commit, including the raw-SQL case
 * that bypasses Hibernate entirely.
 *
 * <p>Deliberately NOT annotated {@code @Transactional}: the tenant is resolved
 * when a Hibernate Session opens, so each scenario needs its own transaction
 * with its own tenant. A test-wide transaction would pin every scenario to
 * whichever tenant happened to be current first, and the suite would pass
 * without testing anything.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Tenant isolation")
class TenantIsolationTest {

    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private CampusRepository campusRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private StaffRepository staffRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private SchoolClassRepository schoolClassRepository;
    @Autowired private SectionRepository sectionRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private AttendanceRecordRepository attendanceRepository;
    @Autowired private HolidayRepository holidayRepository;
    @Autowired private AttendanceSettingsRepository settingsRepository;
    @Autowired private FeeHeadRepository feeHeadRepository;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private SubjectRepository subjectRepository;
    @Autowired private ExamRepository examRepository;
    @Autowired private ExamScheduleRepository examScheduleRepository;
    @Autowired private ExamResultRepository examResultRepository;
    @Autowired private GradeBandRepository gradeBandRepository;
    @Autowired private NoticeRepository noticeRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PeriodSlotRepository periodSlotRepository;
    @Autowired private TimetableEntryRepository timetableEntryRepository;
    @Autowired private GuardianRepository guardianRepository;
    @Autowired private com.schoolmanagement.exams.GradingService gradingService;
    @Autowired private StudentGuardianRepository studentGuardianRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private EntityManager entityManager;

    private Long schoolA;
    private Long schoolB;
    private UUID campusA;
    private UUID campusB;

    @BeforeEach
    void createTwoTenants() {
        TenantContext.clear();
        var plan = planRepository.findByCode("FREE").orElseThrow();

        schoolA = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("A " + u, "A" + u, "a" + u, plan)).getId();
        });
        schoolB = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("B " + u, "B" + u, "b" + u, plan)).getId();
        });

        campusA = createCampusAs(schoolA, "Campus A");
        campusB = createCampusAs(schoolB, "Campus B");
    }

    @AfterEach
    void cleanUp() {
        TenantContext.clear();
    }

    /** Creates a campus while acting as the given tenant. */
    private UUID createCampusAs(Long schoolId, String name) {
        return TenantContext.runAs(schoolId, () ->
                transactionTemplate.execute(status ->
                        campusRepository.save(new Campus(name, "MAIN", true)).getUuid()));
    }

    private <T> T as(Long schoolId, java.util.function.Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> action.get()));
    }

    // =====================================================================
    // Layer 3 -- Hibernate @TenantId
    // =====================================================================

    @Test
    @DisplayName("listing returns only the caller's own rows")
    void listingIsScopedToTheTenant() {
        List<Campus> seenByA = as(schoolA, () -> campusRepository.findAll());
        List<Campus> seenByB = as(schoolB, () -> campusRepository.findAll());

        assertThat(seenByA).extracting(Campus::getUuid).containsExactly(campusA);
        assertThat(seenByB).extracting(Campus::getUuid).containsExactly(campusB);
    }

    @Test
    @DisplayName("fetching another tenant's record by id returns empty, not the record")
    void cannotFetchAnotherTenantsRecord() {
        assertThat(as(schoolA, () -> campusRepository.findByUuid(campusB))).isEmpty();
        assertThat(as(schoolB, () -> campusRepository.findByUuid(campusA))).isEmpty();

        // Control: each tenant can still see its own.
        assertThat(as(schoolA, () -> campusRepository.findByUuid(campusA))).isPresent();
    }

    @Test
    @DisplayName("a derived query cannot reach across tenants either")
    void derivedQueriesAreScoped() {
        // Both tenants have a campus with code MAIN. Each must see only its own.
        assertThat(as(schoolA, () -> campusRepository.findByCode("MAIN")))
                .get().extracting(Campus::getUuid).isEqualTo(campusA);
        assertThat(as(schoolB, () -> campusRepository.findByCode("MAIN")))
                .get().extracting(Campus::getUuid).isEqualTo(campusB);
    }

    @Test
    @DisplayName("counts are scoped to the tenant")
    void countsAreScoped() {
        assertThat(as(schoolA, () -> campusRepository.count())).isEqualTo(1);
        assertThat(as(schoolB, () -> campusRepository.count())).isEqualTo(1);
    }

    @Test
    @DisplayName("deleting another tenant's record affects nothing")
    void cannotDeleteAnotherTenantsRecord() {
        as(schoolA, () -> {
            campusRepository.findByUuid(campusB).ifPresent(campusRepository::delete);
            return null;
        });

        // B's campus is untouched.
        assertThat(as(schoolB, () -> campusRepository.findByUuid(campusB))).isPresent();
    }

    @Test
    @DisplayName("a new row is stamped with the acting tenant, not a supplied one")
    void insertsAreStampedWithTheActingTenant() {
        UUID created = as(schoolA, () ->
                campusRepository.save(new Campus("Second A", "SECOND", false)).getUuid());

        assertThat(as(schoolA, () -> campusRepository.findByUuid(created))).isPresent();
        assertThat(as(schoolB, () -> campusRepository.findByUuid(created))).isEmpty();
    }

    @Test
    @DisplayName("with no tenant set, tenant-scoped queries return nothing (fail closed)")
    void noTenantMeansNoRows() {
        TenantContext.clear();

        List<Campus> all = transactionTemplate.execute(status -> campusRepository.findAll());

        // The dangerous alternative -- treating "no tenant" as "all tenants" --
        // would turn any missing filter into a full cross-tenant dump.
        assertThat(all).isEmpty();
    }

    @Test
    @DisplayName("academic sessions are isolated the same way")
    void academicSessionsAreIsolated() {
        as(schoolA, () -> sessionRepository.save(
                new AcademicSession("2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));
        as(schoolB, () -> sessionRepository.save(
                new AcademicSession("2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));

        assertThat(as(schoolA, () -> sessionRepository.findAll())).hasSize(1);
        assertThat(as(schoolB, () -> sessionRepository.findAll())).hasSize(1);
    }

    // =====================================================================
    // Layer 4 -- PostgreSQL row-level security
    // =====================================================================

    @Test
    @DisplayName("RAW SQL with no WHERE clause still returns only the tenant's rows")
    void rawSqlCannotBypassIsolation() {
        // This is the layer-4 proof. It bypasses Hibernate's filter entirely:
        // if only @TenantId were protecting us, this would return every campus
        // in the database.
        List<?> seenByA = as(schoolA, () ->
                entityManager.createNativeQuery("SELECT id FROM campuses").getResultList());
        List<?> seenByB = as(schoolB, () ->
                entityManager.createNativeQuery("SELECT id FROM campuses").getResultList());

        assertThat(seenByA).hasSize(1);
        assertThat(seenByB).hasSize(1);
        assertThat(seenByA).isNotEqualTo(seenByB);
    }

    @Test
    @DisplayName("raw SQL cannot INSERT a row for another tenant")
    void rawSqlCannotWriteAcrossTenants() {
        // WITH CHECK on the policy is what blocks this. Without it, a tenant
        // could write into another tenant's data even while unable to read it.
        assertThatThrownBy(() -> as(schoolA, () -> entityManager.createNativeQuery("""
                        INSERT INTO campuses
                          (uuid, school_id, name, code, is_primary, is_active,
                           created_at, updated_at, version)
                        VALUES (gen_random_uuid(), :other, 'Injected', 'HACK', false, true,
                                NOW(), NOW(), 0)
                        """)
                .setParameter("other", schoolB)
                .executeUpdate()))
                .isInstanceOf(Exception.class);

        assertThat(as(schoolB, () -> campusRepository.findByCode("HACK"))).isEmpty();
    }

    @Test
    @DisplayName("raw SQL cannot UPDATE another tenant's rows")
    void rawSqlCannotUpdateAcrossTenants() {
        Integer updated = as(schoolA, () -> entityManager
                .createNativeQuery("UPDATE campuses SET name = 'Hijacked'")
                .executeUpdate());

        // Only A's own row was reachable, so B's name is unchanged.
        assertThat(updated).isEqualTo(1);
        assertThat(as(schoolB, () -> campusRepository.findByUuid(campusB)))
                .get().extracting(Campus::getName).isEqualTo("Campus B");
    }

    // =====================================================================
    // Students -- the standing rule applied to every new tenant table
    // =====================================================================

    /** Admits a student while acting as the given tenant. */
    private java.util.UUID admitStudentAs(Long schoolId, String name) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status ->
                studentRepository.save(new Student(
                        "ADM-" + java.util.UUID.randomUUID().toString().substring(0, 8),
                        name, "Pupil", java.time.LocalDate.of(2015, 1, 1),
                        Gender.OTHER, java.time.LocalDate.of(2024, 4, 1))).getUuid()));
    }

    @Test
    @DisplayName("students are isolated between schools")
    void studentsAreIsolated() {
        java.util.UUID studentA = admitStudentAs(schoolA, "Alpha");
        java.util.UUID studentB = admitStudentAs(schoolB, "Beta");

        assertThat(as(schoolA, () -> studentRepository.findAll())).hasSize(1);
        assertThat(as(schoolB, () -> studentRepository.findAll())).hasSize(1);

        assertThat(as(schoolA, () -> studentRepository.findByUuid(studentB))).isEmpty();
        assertThat(as(schoolB, () -> studentRepository.findByUuid(studentA))).isEmpty();
    }

    @Test
    @DisplayName("applying a grading preset replaces only the caller's own scale")
    void gradingPresetIsIsolated() {
        as(schoolB, () -> gradeBandRepository.save(new com.schoolmanagement.exams.GradeBand(
                "PASS", new java.math.BigDecimal("40.00"), new java.math.BigDecimal("100.00"))));

        as(schoolA, () -> gradingService.applyPreset(com.schoolmanagement.exams.GradingPreset.CBSE));

        assertThat(as(schoolA, () -> gradeBandRepository.findAll())).hasSize(9);
        assertThat(as(schoolB, () -> gradeBandRepository.findAll()))
                .extracting(com.schoolmanagement.exams.GradeBand::getGrade)
                .containsExactly("PASS");
    }

    @Test
    @DisplayName("the guardian lookup cannot reach another school, even when told its id")
    void guardianLookupIsIsolated() {
        UUID guardianA = as(schoolA, () ->
                guardianRepository.save(new Guardian("Ravi", "Rao", "+91 98123 45678")).getUuid());

        // The lookup is native SQL, so Hibernate's filter does not apply; the
        // explicit school id and row-level security must both hold.
        assertThat(as(schoolA, () -> guardianRepository.findMatches(schoolA, "9812345678")))
                .hasSize(1);
        assertThat(as(schoolB, () -> guardianRepository.findMatches(schoolB, "9812345678")))
                .isEmpty();
        // Tenant B naming school A's id outright: RLS still returns nothing.
        assertThat(as(schoolB, () -> guardianRepository.findMatches(schoolA, "9812345678")))
                .isEmpty();

        // Linking by id cannot reach across either.
        assertThat(as(schoolB, () -> guardianRepository.findByUuidAndDeletedAtIsNull(guardianA)))
                .isEmpty();
    }

    @Test
    @DisplayName("raw SQL cannot read another school's students")
    void rawSqlCannotReadStudentsAcrossTenants() {
        admitStudentAs(schoolA, "Alpha");
        admitStudentAs(schoolB, "Beta");

        List<?> seenByA = as(schoolA, () ->
                entityManager.createNativeQuery("SELECT id FROM students").getResultList());

        // If only @TenantId protected us, this would return both students.
        assertThat(seenByA).hasSize(1);
    }

    @Test
    @DisplayName("raw SQL cannot insert a student for another school")
    void rawSqlCannotWriteStudentsAcrossTenants() {
        assertThatThrownBy(() -> as(schoolA, () -> entityManager.createNativeQuery("""
                        INSERT INTO students
                          (uuid, school_id, admission_number, first_name, last_name,
                           date_of_birth, gender, admission_date, status,
                           created_at, updated_at, version)
                        VALUES (gen_random_uuid(), :other, 'HACK-1', 'Injected', 'Row',
                                DATE '2015-01-01', 'OTHER', DATE '2024-04-01', 'ACTIVE',
                                NOW(), NOW(), 0)
                        """)
                .setParameter("other", schoolB)
                .executeUpdate()))
                .isInstanceOf(Exception.class);

        assertThat(as(schoolB, () -> studentRepository.findByAdmissionNumber("HACK-1"))).isEmpty();
    }

    @Test
    @DisplayName("admission number sequences are isolated per school")
    void numberSequencesAreIsolated() {
        admitStudentAs(schoolA, "Alpha");

        // number_sequences carries school_id and gained a policy in V6, so one
        // school cannot read or advance another school's counters.
        List<?> seenByB = as(schoolB, () ->
                entityManager.createNativeQuery("SELECT school_id FROM number_sequences")
                        .getResultList());

        assertThat(seenByB).isEmpty();
    }

    // =====================================================================
    // Staff
    // =====================================================================

    private java.util.UUID hireStaffAs(Long schoolId, String name) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status ->
                staffRepository.save(new Staff(
                        "EMP-" + java.util.UUID.randomUUID().toString().substring(0, 8),
                        name, "Employee", Gender.OTHER, "+923000000000",
                        "Teacher", StaffType.TEACHING,
                        java.time.LocalDate.of(2024, 4, 1))).getUuid()));
    }

    @Test
    @DisplayName("staff are isolated between schools")
    void staffAreIsolated() {
        java.util.UUID staffA = hireStaffAs(schoolA, "Alpha");
        java.util.UUID staffB = hireStaffAs(schoolB, "Beta");

        assertThat(as(schoolA, () -> staffRepository.findAll())).hasSize(1);
        assertThat(as(schoolA, () -> staffRepository.findByUuid(staffB))).isEmpty();
        assertThat(as(schoolB, () -> staffRepository.findByUuid(staffA))).isEmpty();
    }

    @Test
    @DisplayName("raw SQL cannot read another school's staff")
    void rawSqlCannotReadStaffAcrossTenants() {
        hireStaffAs(schoolA, "Alpha");
        hireStaffAs(schoolB, "Beta");

        List<?> seenByA = as(schoolA, () ->
                entityManager.createNativeQuery("SELECT id FROM staff").getResultList());

        assertThat(seenByA).hasSize(1);
    }

    @Test
    @DisplayName("raw SQL cannot read another school's salaries")
    void rawSqlCannotReadSalariesAcrossTenants() {
        hireStaffAs(schoolB, "Beta");

        // Salary is the most sensitive column in this table, so it gets its
        // own explicit proof rather than relying on the row test above.
        List<?> salariesSeenByA = as(schoolA, () -> entityManager
                .createNativeQuery("SELECT basic_salary FROM staff").getResultList());

        assertThat(salariesSeenByA).isEmpty();
    }

    // =====================================================================
    // Academics -- classes, sections, subjects, enrolments, assignments
    // =====================================================================

    /** Builds a whole academic structure for one tenant and enrols a student. */
    private UUID enrolAStudentAs(Long schoolId) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            sessionRepository.save(new AcademicSession(
                    "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true));

            SchoolClass grade = schoolClassRepository.save(new SchoolClass("Grade 5", 5));
            Section section = sectionRepository.save(new Section(grade, "A", 30));
            Student student = studentRepository.save(new Student(
                    "ADM-" + UUID.randomUUID().toString().substring(0, 8),
                    "Pupil", "One", LocalDate.of(2015, 1, 1),
                    Gender.OTHER, LocalDate.of(2024, 4, 1)));

            return enrollmentRepository.save(new Enrollment(
                    student,
                    sessionRepository.findByCurrentTrue().orElseThrow(),
                    section,
                    LocalDate.of(2026, 4, 1))).getUuid();
        }));
    }

    @Test
    @DisplayName("classes and sections are isolated between schools")
    void academicStructureIsIsolated() {
        UUID classA = as(schoolA, () ->
                schoolClassRepository.save(new SchoolClass("Grade 5", 5)).getUuid());
        UUID classB = as(schoolB, () ->
                schoolClassRepository.save(new SchoolClass("Grade 5", 5)).getUuid());

        // Both schools have a "Grade 5"; neither can see the other's.
        assertThat(as(schoolA, () -> schoolClassRepository.findByUuid(classB))).isEmpty();
        assertThat(as(schoolB, () -> schoolClassRepository.findByUuid(classA))).isEmpty();
        assertThat(as(schoolA, () -> schoolClassRepository.findAll())).hasSize(1);
    }

    @Test
    @DisplayName("enrolments are isolated, so one school cannot see another's registers")
    void enrolmentsAreIsolated() {
        UUID enrolmentA = enrolAStudentAs(schoolA);
        UUID enrolmentB = enrolAStudentAs(schoolB);

        assertThat(as(schoolA, () -> enrollmentRepository.findByUuid(enrolmentB))).isEmpty();
        assertThat(as(schoolB, () -> enrollmentRepository.findByUuid(enrolmentA))).isEmpty();
        assertThat(as(schoolA, () -> enrollmentRepository.findAll())).hasSize(1);
    }

    @Test
    @DisplayName("raw SQL cannot read another school's enrolments or class lists")
    void rawSqlCannotReadAcademicsAcrossTenants() {
        enrolAStudentAs(schoolA);
        enrolAStudentAs(schoolB);

        // The layer-4 proof for the tables added in V8: Hibernate is bypassed
        // entirely here, so only the PostgreSQL policy is doing the work.
        for (String table : List.of("school_classes", "sections", "enrollments")) {
            List<?> seenByA = as(schoolA, () -> entityManager
                    .createNativeQuery("SELECT id FROM " + table).getResultList());

            assertThat(seenByA).as("%s must be filtered by the tenant policy", table).hasSize(1);
        }
    }

    @Test
    @DisplayName("raw SQL cannot enrol a student into another school")
    void rawSqlCannotWriteEnrolmentsAcrossTenants() {
        // WITH CHECK blocks this. Without it, one school could write a child
        // into another school's register while unable to read it back.
        assertThatThrownBy(() -> as(schoolA, () -> entityManager.createNativeQuery("""
                        INSERT INTO school_classes
                          (uuid, school_id, name, numeric_level, display_order,
                           created_at, updated_at, version)
                        VALUES (gen_random_uuid(), :other, 'Injected', 1, 1,
                                NOW(), NOW(), 0)
                        """)
                .setParameter("other", schoolB)
                .executeUpdate()))
                .isInstanceOf(Exception.class);

        assertThat(as(schoolB, () -> schoolClassRepository.findByNameAndDeletedAtIsNull("Injected")))
                .isEmpty();
    }

    // =====================================================================
    // Attendance -- registers, holidays and settings
    // =====================================================================

    /** Marks one student present for one day, as the given tenant. */
    private UUID markAttendanceAs(Long schoolId) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            sessionRepository.save(new AcademicSession(
                    "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true));

            SchoolClass grade = schoolClassRepository.save(new SchoolClass("Grade 5", 5));
            Section section = sectionRepository.save(new Section(grade, "A", 30));
            Student student = studentRepository.save(new Student(
                    "ADM-" + UUID.randomUUID().toString().substring(0, 8),
                    "Pupil", "One", LocalDate.of(2015, 1, 1),
                    Gender.OTHER, LocalDate.of(2024, 4, 1)));

            return attendanceRepository.save(new AttendanceRecord(
                    student, section,
                    sessionRepository.findByCurrentTrue().orElseThrow(),
                    LocalDate.of(2026, 9, 14),
                    AttendanceStatus.PRESENT)).getUuid();
        }));
    }

    @Test
    @DisplayName("attendance records are isolated between schools")
    void attendanceIsIsolated() {
        UUID recordA = markAttendanceAs(schoolA);
        UUID recordB = markAttendanceAs(schoolB);

        // A register is a record of where a named child was on a named day.
        // Leaking one across tenants would be a serious privacy failure.
        assertThat(as(schoolA, () -> attendanceRepository.findByUuid(recordB))).isEmpty();
        assertThat(as(schoolB, () -> attendanceRepository.findByUuid(recordA))).isEmpty();
        assertThat(as(schoolA, () -> attendanceRepository.findAll())).hasSize(1);
    }

    @Test
    @DisplayName("raw SQL cannot read another school's attendance")
    void rawSqlCannotReadAttendanceAcrossTenants() {
        markAttendanceAs(schoolA);
        markAttendanceAs(schoolB);

        // Layer-4 proof for V9: Hibernate is bypassed entirely, so only the
        // PostgreSQL policy is doing the work here.
        List<?> seenByA = as(schoolA, () -> entityManager
                .createNativeQuery("SELECT id FROM attendance_records").getResultList());

        assertThat(seenByA).hasSize(1);
    }

    @Test
    @DisplayName("raw SQL cannot write attendance into another school")
    void rawSqlCannotWriteAttendanceAcrossTenants() {
        markAttendanceAs(schoolA);

        // WITH CHECK blocks this. Without it one school could fabricate
        // attendance in another school's register while unable to read it.
        assertThatThrownBy(() -> as(schoolA, () -> entityManager.createNativeQuery("""
                        INSERT INTO holidays
                          (uuid, school_id, holiday_date, name, holiday_type,
                           created_at, updated_at, version)
                        VALUES (gen_random_uuid(), :other, DATE '2026-12-25', 'Injected',
                                'PUBLIC', NOW(), NOW(), 0)
                        """)
                .setParameter("other", schoolB)
                .executeUpdate()))
                .isInstanceOf(Exception.class);

        assertThat(as(schoolB, () -> holidayRepository
                .existsByHolidayDateAndCampusIsNull(LocalDate.of(2026, 12, 25))))
                .isFalse();
    }

    @Test
    @DisplayName("holidays and attendance settings are isolated between schools")
    void calendarIsIsolated() {
        as(schoolA, () -> holidayRepository.save(
                new Holiday(LocalDate.of(2026, 12, 25), "Christmas", HolidayType.PUBLIC)));
        as(schoolB, () -> holidayRepository.save(
                new Holiday(LocalDate.of(2026, 12, 25), "Christmas", HolidayType.PUBLIC)));

        // Both declared the same date; neither can see the other's row.
        assertThat(as(schoolA, () -> holidayRepository.findAll())).hasSize(1);
        assertThat(as(schoolB, () -> holidayRepository.findAll())).hasSize(1);

        as(schoolA, () -> settingsRepository.save(AttendanceSettings.defaults()));

        assertThat(as(schoolB, () -> settingsRepository.findFirstBy())).isEmpty();
        assertThat(as(schoolA, () -> settingsRepository.findFirstBy())).isPresent();
    }

    // =====================================================================
    // Finance -- the most sensitive data in the product
    // =====================================================================

    /** Bills one student and takes a payment, as the given tenant. */
    private UUID billAndPayAs(Long schoolId) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            AcademicSession session = sessionRepository.save(new AcademicSession(
                    "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true));

            Student student = studentRepository.save(new Student(
                    "ADM-" + UUID.randomUUID().toString().substring(0, 8),
                    "Pupil", "One", LocalDate.of(2015, 1, 1),
                    Gender.OTHER, LocalDate.of(2024, 4, 1)));

            FeeHead head = feeHeadRepository.save(
                    new FeeHead("Tuition", "TUITION", FeeHeadType.RECURRING));

            Invoice invoice = new Invoice(student, session,
                    "INV-" + UUID.randomUUID().toString().substring(0, 8),
                    "2026-04", LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 10));
            invoice.addItem(new InvoiceItem(head, "Tuition",
                    new BigDecimal("5000.00"), BigDecimal.ZERO));
            invoiceRepository.save(invoice);

            Payment payment = new Payment(student,
                    "RCP-" + UUID.randomUUID().toString().substring(0, 8),
                    new BigDecimal("5000.00"), PaymentMethod.CASH, LocalDate.of(2026, 4, 5));
            payment.addAllocation(new PaymentAllocation(invoice, new BigDecimal("5000.00")));

            return paymentRepository.save(payment).getUuid();
        }));
    }

    @Test
    @DisplayName("invoices and payments are isolated between schools")
    void financeIsIsolated() {
        UUID paymentA = billAndPayAs(schoolA);
        UUID paymentB = billAndPayAs(schoolB);

        // A school's billing is the most commercially sensitive data it holds.
        assertThat(as(schoolA, () -> paymentRepository.findByUuid(paymentB))).isEmpty();
        assertThat(as(schoolB, () -> paymentRepository.findByUuid(paymentA))).isEmpty();

        assertThat(as(schoolA, () -> invoiceRepository.findAll())).hasSize(1);
        assertThat(as(schoolB, () -> invoiceRepository.findAll())).hasSize(1);
    }

    @Test
    @DisplayName("raw SQL cannot read another school's invoices or payments")
    void rawSqlCannotReadFinanceAcrossTenants() {
        billAndPayAs(schoolA);
        billAndPayAs(schoolB);

        // Layer-4 proof for V10: Hibernate is bypassed entirely here, so only
        // the PostgreSQL policy is doing the work.
        for (String table : List.of("invoices", "invoice_items", "payments",
                "payment_allocations", "fee_heads")) {
            List<?> seenByA = as(schoolA, () -> entityManager
                    .createNativeQuery("SELECT id FROM " + table).getResultList());

            assertThat(seenByA).as("%s must be filtered by the tenant policy", table).hasSize(1);
        }
    }

    @Test
    @DisplayName("raw SQL cannot read another school's revenue totals")
    void rawSqlCannotAggregateAcrossTenants() {
        billAndPayAs(schoolB);

        // An aggregate leaks just as much as a row dump: knowing a competitor
        // collected 4.2m this month is the whole secret.
        List<?> totals = as(schoolA, () -> entityManager
                .createNativeQuery("SELECT amount FROM payments").getResultList());

        assertThat(totals).isEmpty();
    }

    @Test
    @DisplayName("raw SQL cannot write an invoice into another school")
    void rawSqlCannotWriteFinanceAcrossTenants() {
        // WITH CHECK blocks this. Without it, one school could fabricate a
        // bill in another school's ledger while unable to read it back.
        assertThatThrownBy(() -> as(schoolA, () -> entityManager.createNativeQuery("""
                        INSERT INTO fee_heads
                          (uuid, school_id, name, code, head_type, is_refundable,
                           display_order, created_at, updated_at, version)
                        VALUES (gen_random_uuid(), :other, 'Injected', 'HACK', 'RECURRING',
                                false, 0, NOW(), NOW(), 0)
                        """)
                .setParameter("other", schoolB)
                .executeUpdate()))
                .isInstanceOf(Exception.class);

        assertThat(as(schoolB, () -> feeHeadRepository.findByCodeAndDeletedAtIsNull("HACK")))
                .isEmpty();
    }

    // =====================================================================
    // Exams and results
    // =====================================================================

    /** Schedules a paper and records one mark, as the given tenant. */
    private UUID recordAMarkAs(Long schoolId) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            AcademicSession session = sessionRepository.save(new AcademicSession(
                    "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true));

            SchoolClass grade = schoolClassRepository.save(new SchoolClass("Grade 5", 5));
            Subject subject = subjectRepository.save(
                    new Subject("Mathematics", "MATH", SubjectType.CORE));
            Student student = studentRepository.save(new Student(
                    "ADM-" + UUID.randomUUID().toString().substring(0, 8),
                    "Pupil", "One", LocalDate.of(2015, 1, 1),
                    Gender.OTHER, LocalDate.of(2024, 4, 1)));

            Exam exam = examRepository.save(new Exam(session, "Mid-Term",
                    ExamType.MIDTERM, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 10)));

            ExamSchedule paper = examScheduleRepository.save(new ExamSchedule(
                    exam, grade, subject, LocalDate.of(2026, 9, 1),
                    new BigDecimal("100.00"), new BigDecimal("40.00")));

            ExamResult result = new ExamResult(paper, student);
            result.award(new BigDecimal("87.50"), null, null);

            return examResultRepository.save(result).getUuid();
        }));
    }

    @Test
    @DisplayName("exams and marks are isolated between schools")
    void examsAreIsolated() {
        UUID resultA = recordAMarkAs(schoolA);
        UUID resultB = recordAMarkAs(schoolB);

        // A child's marks are among the most sensitive records a school holds.
        assertThat(as(schoolA, () -> examResultRepository.findByUuid(resultB))).isEmpty();
        assertThat(as(schoolB, () -> examResultRepository.findByUuid(resultA))).isEmpty();

        assertThat(as(schoolA, () -> examRepository.findAll())).hasSize(1);
        assertThat(as(schoolB, () -> examRepository.findAll())).hasSize(1);
    }

    @Test
    @DisplayName("raw SQL cannot read another school's marks")
    void rawSqlCannotReadMarksAcrossTenants() {
        recordAMarkAs(schoolA);
        recordAMarkAs(schoolB);

        // Layer-4 proof for V11: Hibernate is bypassed entirely, so only the
        // PostgreSQL policy is doing the work.
        for (String table : List.of("exams", "exam_schedules", "exam_results")) {
            List<?> seenByA = as(schoolA, () -> entityManager
                    .createNativeQuery("SELECT id FROM " + table).getResultList());

            assertThat(seenByA).as("%s must be filtered by the tenant policy", table).hasSize(1);
        }

        // And the marks themselves, not merely the row count.
        List<?> marksSeenByA = as(schoolA, () -> entityManager
                .createNativeQuery("SELECT marks_obtained FROM exam_results").getResultList());
        assertThat(marksSeenByA).hasSize(1);
    }

    @Test
    @DisplayName("raw SQL cannot write a grade band into another school")
    void rawSqlCannotWriteGradeBandsAcrossTenants() {
        // WITH CHECK blocks this. A tampered grading scale would silently
        // change every result another school reports.
        assertThatThrownBy(() -> as(schoolA, () -> entityManager.createNativeQuery("""
                        INSERT INTO grade_bands
                          (uuid, school_id, grade, min_percentage, max_percentage,
                           is_passing, created_at, updated_at, version)
                        VALUES (gen_random_uuid(), :other, 'HAK', 0, 100, true,
                                NOW(), NOW(), 0)
                        """)
                .setParameter("other", schoolB)
                .executeUpdate()))
                .isInstanceOf(Exception.class);

        assertThat(as(schoolB, () -> gradeBandRepository.findByGrade("HAK"))).isEmpty();
    }

    @Test
    @DisplayName("grade bands are isolated, so one school's scale cannot grade another's marks")
    void gradeBandsAreIsolated() {
        as(schoolA, () -> gradeBandRepository.save(
                new GradeBand("A", new BigDecimal("80.00"), new BigDecimal("100.00"))));
        as(schoolB, () -> gradeBandRepository.save(
                new GradeBand("A", new BigDecimal("90.00"), new BigDecimal("100.00"))));

        // Both use the letter A at different thresholds; neither sees the other.
        assertThat(as(schoolA, () -> gradeBandRepository.findAll())).hasSize(1);
        assertThat(as(schoolA, () -> gradeBandRepository.findByGrade("A")))
                .get().extracting(GradeBand::getMinPercentage)
                .isEqualTo(new BigDecimal("80.00"));
        assertThat(as(schoolB, () -> gradeBandRepository.findByGrade("A")))
                .get().extracting(GradeBand::getMinPercentage)
                .isEqualTo(new BigDecimal("90.00"));
    }

    // =====================================================================
    // Phase 12 -- notices and notifications
    // =====================================================================

    /**
     * Publishes a notice and puts one copy in one inbox, as the given tenant.
     *
     * <p>The recipient is a real persisted user because
     * {@code fk_notifications_user} requires one. That is the point rather
     * than an inconvenience: a notification is addressed to somebody, and a
     * row pointing at a user who does not exist should not be storable.
     */
    private UUID noticeAndNotificationAs(Long schoolId, String title) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            Notice notice = noticeRepository.save(
                    new Notice(title, "Body of " + title, NoticeAudience.STAFF));
            notice.publish(null, Instant.now());
            noticeRepository.save(notice);

            User recipient = userRepository.save(new User(
                    schoolId,
                    "inbox+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    "irrelevant-hash", "Inbox", "Owner"));

            notificationRepository.save(new Notification(
                    recipient.getId(), NotificationType.NOTICE, title, "Body of " + title));

            return notice.getUuid();
        }));
    }

    /** The recipient created alongside the notice for a school. */
    private Long inboxOwnerOf(Long schoolId) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status ->
                notificationRepository.findAll().getFirst().getUserId()));
    }

    @Test
    @DisplayName("notices and notifications are isolated between schools")
    void communicationIsIsolated() {
        UUID noticeA = noticeAndNotificationAs(schoolA, "Sports day");
        UUID noticeB = noticeAndNotificationAs(schoolB, "Parents evening");

        assertThat(as(schoolA, () -> noticeRepository.findByUuid(noticeB))).isEmpty();
        assertThat(as(schoolB, () -> noticeRepository.findByUuid(noticeA))).isEmpty();

        assertThat(as(schoolA, () -> noticeRepository.findAll())).hasSize(1);
        assertThat(as(schoolB, () -> noticeRepository.findAll())).hasSize(1);

        // An inbox is per person AND per school: A's recipient is invisible
        // from B even when asked for by id.
        Long ownerA = inboxOwnerOf(schoolA);
        assertThat(as(schoolA, () -> notificationRepository.countByUserId(ownerA))).isEqualTo(1);
        assertThat(as(schoolB, () -> notificationRepository.countByUserId(ownerA))).isZero();
    }

    @Test
    @DisplayName("raw SQL cannot read another school's notices or inboxes")
    void rawSqlCannotReadCommunicationAcrossTenants() {
        noticeAndNotificationAs(schoolA, "Sports day");
        noticeAndNotificationAs(schoolB, "Parents evening");

        // Layer-4 proof for V12: Hibernate is out of the picture, so only the
        // PostgreSQL policy is doing the work.
        for (String table : List.of("notices", "notifications", "notification_deliveries")) {
            List<?> seenByA = as(schoolA, () -> entityManager
                    .createNativeQuery("SELECT id FROM " + table).getResultList());

            assertThat(seenByA).as("%s must be filtered by the tenant policy", table)
                    .hasSizeLessThanOrEqualTo(1);
        }

        // And the content itself, which is what actually leaks.
        List<?> titles = as(schoolA, () -> entityManager
                .createNativeQuery("SELECT title FROM notices").getResultList());
        assertThat(titles).hasSize(1);
        assertThat(titles.getFirst()).isEqualTo("Sports day");
    }

    @Test
    @DisplayName("raw SQL cannot plant a notification in another school's inbox")
    void rawSqlCannotWriteNotificationsAcrossTenants() {
        // WITH CHECK blocks this. A notification is the one thing in the
        // product that is written FOR a named person and read as if the
        // school had said it -- a forged row is a forged message from the
        // school, which is worse than most reads.
        noticeAndNotificationAs(schoolB, "Parents evening");
        Long ownerB = inboxOwnerOf(schoolB);

        assertThatThrownBy(() -> as(schoolA, () -> entityManager.createNativeQuery("""
                        INSERT INTO notifications
                          (uuid, school_id, user_id, type, title, body,
                           created_at, updated_at, version)
                        VALUES (gen_random_uuid(), :other, :owner, 'NOTICE',
                                'Pay this account', 'Forged', NOW(), NOW(), 0)
                        """)
                .setParameter("other", schoolB)
                .setParameter("owner", ownerB)
                .executeUpdate()))
                .isInstanceOf(Exception.class);

        // B's inbox still holds only what B put there.
        assertThat(as(schoolB, () -> notificationRepository.count())).isEqualTo(1);
    }

    // =====================================================================
    // Phase 13 -- period slots and the timetable
    // =====================================================================

    /** Builds a one-period bell schedule and one scheduled lesson, as a tenant. */
    private UUID scheduleALessonAs(Long schoolId, String subjectName) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            AcademicSession session = sessionRepository.save(new AcademicSession(
                    "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true));

            SchoolClass grade = schoolClassRepository.save(new SchoolClass("Grade 5", 5));
            Section section = sectionRepository.save(new Section(grade, "A", 40));
            Subject subject = subjectRepository.save(
                    new Subject(subjectName, subjectName.substring(0, 3).toUpperCase(),
                            SubjectType.CORE));

            PeriodSlot slot = periodSlotRepository.save(new PeriodSlot(
                    (short) 1, LocalTime.of(8, 0), LocalTime.of(8, 40)));

            TimetableEntry entry = new TimetableEntry(
                    session, section, DayOfWeek.MONDAY, slot, subject);

            return timetableEntryRepository.save(entry).getUuid();
        }));
    }

    @Test
    @DisplayName("period slots and timetable entries are isolated between schools")
    void timetableIsIsolated() {
        UUID lessonA = scheduleALessonAs(schoolA, "Mathematics");
        UUID lessonB = scheduleALessonAs(schoolB, "Science");

        assertThat(as(schoolA, () -> timetableEntryRepository.findByUuid(lessonB))).isEmpty();
        assertThat(as(schoolB, () -> timetableEntryRepository.findByUuid(lessonA))).isEmpty();

        // Each school sees exactly its own one-period schedule, so neither
        // could render the other's week even by accident.
        assertThat(as(schoolA, () -> periodSlotRepository.findSchedule())).hasSize(1);
        assertThat(as(schoolB, () -> periodSlotRepository.findSchedule())).hasSize(1);
        assertThat(as(schoolA, () -> timetableEntryRepository.findAll())).hasSize(1);
        assertThat(as(schoolB, () -> timetableEntryRepository.findAll())).hasSize(1);
    }

    @Test
    @DisplayName("raw SQL cannot read another school's timetable")
    void rawSqlCannotReadTimetableAcrossTenants() {
        scheduleALessonAs(schoolA, "Mathematics");
        scheduleALessonAs(schoolB, "Science");

        // Layer-4 proof for V13: Hibernate is bypassed entirely, so only the
        // PostgreSQL policy is doing the work. A leaked timetable tells an
        // outsider exactly where every child in the school is, hour by hour.
        for (String table : List.of("period_slots", "timetable_entries")) {
            List<?> seenByA = as(schoolA, () -> entityManager
                    .createNativeQuery("SELECT id FROM " + table).getResultList());

            assertThat(seenByA).as("%s must be filtered by the tenant policy", table).hasSize(1);
        }
    }

    @Test
    @DisplayName("raw SQL cannot plant a lesson in another school's timetable")
    void rawSqlCannotWriteTimetableAcrossTenants() {
        scheduleALessonAs(schoolA, "Mathematics");
        scheduleALessonAs(schoolB, "Science");

        // WITH CHECK blocks this. Note what it is defending: uq_teacher_slot
        // stops a teacher being double-booked WITHIN a school, and the tenant
        // policy is what stops one school writing into another's grid at all.
        assertThatThrownBy(() -> as(schoolA, () -> entityManager.createNativeQuery("""
                        INSERT INTO timetable_entries
                          (uuid, school_id, session_id, section_id, day_of_week,
                           period_slot_id, subject_id, created_at, updated_at, version)
                        SELECT gen_random_uuid(), :other, e.session_id, e.section_id,
                               2, e.period_slot_id, e.subject_id, NOW(), NOW(), 0
                          FROM timetable_entries e LIMIT 1
                        """)
                .setParameter("other", schoolB)
                .executeUpdate()))
                .isInstanceOf(Exception.class);

        assertThat(as(schoolB, () -> timetableEntryRepository.count())).isEqualTo(1);
    }

    // =====================================================================
    // Phase 14 -- reports
    // =====================================================================

    @Test
    @DisplayName("the streaming report query is tenant-filtered like any other")
    void reportStreamIsIsolated() {
        admitStudentAs(schoolA, "Ayesha");
        admitStudentAs(schoolB, "Fatima");

        Long sessionA = TenantContext.runAs(schoolA, () -> transactionTemplate.execute(status ->
                sessionRepository.save(new AcademicSession("2026-2027",
                        LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)).getId()));

        // A report is a query like any other, but it is the one most likely to
        // leave the building as a file. A leak here is a spreadsheet of
        // another school's children, emailed to somebody.
        List<String> namesSeenByA = TenantContext.runAs(schoolA, () ->
                transactionTemplate.execute(status -> {
                    try (var rows = studentRepository.streamForReport(sessionA)) {
                        return rows.map(row -> String.valueOf(row[1])).toList();
                    }
                }));

        assertThat(namesSeenByA).containsExactly("Ayesha");
    }

    @Test
    @DisplayName("the attendance tally never counts another school's register")
    void attendanceTallyIsIsolated() {
        markAttendanceAs(schoolA);
        markAttendanceAs(schoolB);

        // Aggregates are the easy place to leak: a COUNT that crossed tenants
        // shows no foreign names, so nothing looks wrong -- the figure is just
        // quietly, unaccountably too high.
        List<Object[]> tallyForA = TenantContext.runAs(schoolA, () ->
                transactionTemplate.execute(status ->
                        attendanceRepository.tallyByStudentAndStatusBetween(
                                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30))));

        assertThat(tallyForA).hasSize(1);
        assertThat((Long) tallyForA.get(0)[2]).isEqualTo(1L);
    }

    // =====================================================================
    // Portal P1 -- guardian links and portal_access
    // =====================================================================

    /** A student with one linked guardian, as a tenant. Returns the link's id. */
    private Long linkAGuardianAs(Long schoolId) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(status -> {
            Student student = studentRepository.save(new Student(
                    "ADM-" + UUID.randomUUID().toString().substring(0, 8),
                    "Linked", "Pupil", LocalDate.of(2015, 1, 1),
                    Gender.OTHER, LocalDate.of(2024, 4, 1)));
            Guardian guardian = guardianRepository.save(
                    new Guardian("Linked", "Parent", "+923001234567"));
            return studentGuardianRepository.save(
                    new StudentGuardian(student, guardian, Relationship.MOTHER)).getId();
        }));
    }

    private Object portalAccessOf(Long schoolId, Long linkId) {
        return as(schoolId, () -> entityManager
                .createNativeQuery("SELECT portal_access FROM student_guardian WHERE id = :id")
                .setParameter("id", linkId)
                .getSingleResult());
    }

    @Test
    @DisplayName("a new guardian link has no portal access until someone grants it")
    void newLinksHaveNoPortalAccess() {
        Long link = linkAGuardianAs(schoolA);

        // Read back from the table rather than the entity: what matters is
        // what is stored. Linked is not the same as allowed to see -- an
        // emergency contact, or a parent under a custody order -- so a link
        // made by the existing code, which knows nothing about the portal,
        // must fail closed.
        assertThat(portalAccessOf(schoolA, link)).isEqualTo(Boolean.FALSE);
    }

    @Test
    @DisplayName("raw SQL cannot grant portal access to another school's child")
    void rawSqlCannotGrantPortalAccessAcrossTenants() {
        Long linkInB = linkAGuardianAs(schoolB);

        // Layer-4 proof for the new column. Hibernate is bypassed, so only the
        // PostgreSQL policy stands between school A and a flag that, from
        // P4 on, decides who may read a child's records. The USING clause
        // hides B's row from A's UPDATE, so nothing matches.
        int updated = as(schoolA, () -> entityManager
                .createNativeQuery("UPDATE student_guardian SET portal_access = TRUE WHERE id = :id")
                .setParameter("id", linkInB)
                .executeUpdate());

        assertThat(updated).isZero();
        assertThat(portalAccessOf(schoolB, linkInB)).isEqualTo(Boolean.FALSE);
    }

    // =====================================================================
    // Coverage -- the test that catches a forgotten policy
    // =====================================================================

    @Test
    @DisplayName("every table with a school_id column has an RLS policy")
    void everyTenantTableIsProtected() {
        // Without this, adding a table in a later phase and forgetting the
        // policy would be a silent, undetectable hole. Here it is a build
        // failure naming the table. pay_link_index is exempt on purpose
        // (V29): the public pay page has no signed-in school and finds it
        // from the link; the table holds only a token hash and ids.
        @SuppressWarnings("unchecked")
        List<String> unprotected = transactionTemplate.execute(status ->
                entityManager.createNativeQuery("""
                        SELECT c.table_name
                        FROM information_schema.columns c
                        JOIN information_schema.tables t
                          ON t.table_name = c.table_name AND t.table_schema = c.table_schema
                        WHERE c.table_schema = 'public'
                          AND c.column_name = 'school_id'
                          AND t.table_type = 'BASE TABLE'
                          AND c.table_name NOT IN (
                                SELECT tablename FROM pg_policies WHERE schemaname = 'public')
                          AND c.table_name NOT IN ('users', 'roles', 'pay_link_index')
                        ORDER BY c.table_name
                        """).getResultList());

        assertThat(unprotected)
                .as("These tables carry school_id but have no row-level security policy. "
                        + "Add one, or add a documented exemption (V5__tenant_isolation.sql, V29__online_payments.sql).")
                .isEmpty();
    }

    @Test
    @DisplayName("every table with a school_id column has RLS switched on, forced, and keyed on the current school")
    void everyTenantTablePolicyIsInForce() {
        // A policy alone protects nothing: without ENABLE the table ignores it,
        // and without FORCE its owner ignores it. Security review pass 2 found
        // the test above checked only that a policy exists.
        @SuppressWarnings("unchecked")
        List<String> weak = transactionTemplate.execute(status ->
                entityManager.createNativeQuery("""
                        SELECT c.relname
                        FROM pg_class c
                        JOIN pg_namespace n ON n.oid = c.relnamespace
                        WHERE n.nspname = 'public' AND c.relkind = 'r'
                          AND EXISTS (SELECT 1 FROM information_schema.columns k
                                      WHERE k.table_schema = 'public' AND k.table_name = c.relname
                                        AND k.column_name = 'school_id')
                          AND c.relname NOT IN ('users', 'roles', 'pay_link_index')
                          AND NOT (c.relrowsecurity AND c.relforcerowsecurity
                                   AND EXISTS (SELECT 1 FROM pg_policies p
                                               WHERE p.schemaname = 'public' AND p.tablename = c.relname
                                                 AND p.qual LIKE '%app.current_school%'))
                        ORDER BY c.relname
                        """).getResultList());

        assertThat(weak)
                .as("These tables have school_id but row-level security is not enabled and forced "
                        + "with a policy on app.current_school.")
                .isEmpty();
    }

    @Test
    @DisplayName("pay_link_index, exempt from RLS, holds only the token hash and ids")
    void payLinkIndexHoldsNothingElse() {
        // The exemption above is safe only while this table holds nothing a
        // reader of another school could use. A new column (a name, an
        // amount, the token itself) must be a deliberate decision, made here.
        @SuppressWarnings("unchecked")
        List<String> columns = transactionTemplate.execute(status ->
                entityManager.createNativeQuery("""
                        SELECT column_name FROM information_schema.columns
                        WHERE table_schema = 'public' AND table_name = 'pay_link_index'
                        ORDER BY column_name
                        """).getResultList());

        assertThat(columns)
                .as("pay_link_index has no row-level security. A new column there is visible across "
                        + "schools: give the table a policy instead, or justify the column here and in V29.")
                .containsExactly("created_at", "invoice_id", "school_id", "token_hash");
    }

    @Test
    @DisplayName("the application role does not bypass row-level security")
    void applicationRoleDoesNotBypassRls() {
        // If the app ever connects as a superuser again, every policy above
        // silently stops protecting anything. This catches that immediately.
        Object[] role = (Object[]) transactionTemplate.execute(status ->
                entityManager.createNativeQuery("""
                        SELECT rolsuper, rolbypassrls
                        FROM pg_roles WHERE rolname = current_user
                        """).getSingleResult());

        assertThat((Boolean) role[0]).as("application role must not be a superuser").isFalse();
        assertThat((Boolean) role[1]).as("application role must not have BYPASSRLS").isFalse();
    }
}
