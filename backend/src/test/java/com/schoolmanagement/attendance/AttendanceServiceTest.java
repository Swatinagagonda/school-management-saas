package com.schoolmanagement.attendance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.attendance.dto.AttendanceRosterResponse;
import com.schoolmanagement.attendance.dto.AttendanceSettingsRequest;
import com.schoolmanagement.attendance.dto.AttendanceSummaryResponse;
import com.schoolmanagement.attendance.dto.HolidayRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceRequest;
import com.schoolmanagement.attendance.dto.MarkAttendanceResponse;
import com.schoolmanagement.attendance.dto.PendingSectionResponse;
import com.schoolmanagement.attendance.dto.RegisterResponse;
import com.schoolmanagement.attendance.dto.RegisterRow;
import com.schoolmanagement.attendance.dto.StudentAttendanceEntry;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.dto.EnrollmentRequest;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.people.assignment.TeacherAssignmentService;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentRequest;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Attendance: marking, the register, percentages and the calendar rules.
 *
 * <p>Not {@code @Transactional}: the tenant is resolved when a Hibernate
 * Session opens, so each scenario runs in its own transaction with the tenant
 * already set.
 *
 * <p>Most scenarios run as an administrator, established by putting a
 * {@link UserPrincipal} holding {@code academics:manage} into the security
 * context. That is not a shortcut around ATT-9 -- the teacher-authorisation
 * cases below deliberately swap in a principal without it.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Attendance")
class AttendanceServiceTest {

    @Autowired private AttendanceService attendance;
    @Autowired private AttendanceCalendarService calendar;
    @Autowired private AcademicStructureService structure;
    @Autowired private EnrollmentService enrollments;
    @Autowired private StudentService students;
    @Autowired private StaffService staffService;
    @Autowired private TeacherAssignmentService assignmentService;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;

    private Long schoolId;
    private ClassResponse grade;
    private SectionResponse section;

    /**
     * A Monday in the past: safely a working day under the default settings,
     * and never in the future however long this suite lives.
     */
    private static final LocalDate MONDAY = LocalDate.of(2026, 9, 14);
    private static final LocalDate TUESDAY = MONDAY.plusDays(1);
    private static final LocalDate SUNDAY = MONDAY.minusDays(1);
    /** The Monday before, so a multi-day scenario still fits entirely in the past. */
    private static final LocalDate PREVIOUS_MONDAY = MONDAY.minusDays(7);

    @BeforeEach
    void setUpSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();

        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Att " + u, "AT" + u, "at" + u, premium)).getId();
        });

        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));

        actAsAdmin();
        grade = as(() -> structure.createClass(new ClassRequest("Grade 5", 5, null)));
        section = as(() -> structure.createSection(
                grade.id(), new SectionRequest("A", 40, null)));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    /**
     * Signs in as a real persisted user holding the given role.
     *
     * <p>Builds the principal with {@link UserPrincipal#from(User)} from a row
     * that actually exists, rather than a hand-made stub. That keeps the test
     * on the same path production uses -- permissions come from the role
     * seeded in V3, so a change there shows up here instead of being masked by
     * a fabricated permission set.
     */
    private User signInAs(String roleCode, String emailLocalPart) {
        Long userId = as(() -> {
            Role role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId,
                    emailLocalPart + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Test", roleCode);
            user.addRole(role);
            return userRepository.save(user).getId();
        });

        User loaded = as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow());
        UserPrincipal principal = UserPrincipal.from(loaded);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
        return loaded;
    }

    private void actAsAdmin() {
        signInAs("SCHOOL_ADMIN", "admin");
    }

    /** Re-establishes the security context as an existing user. */
    private void signInAsExisting(Long userId) {
        User loaded = as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow());
        UserPrincipal principal = UserPrincipal.from(loaded);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
    }

    // ---------------------------------------------------------------- fixtures

    private StudentDetail student(String first) {
        return as(() -> students.admit(new StudentRequest(
                first, "Pupil", LocalDate.of(2015, 1, 1), Gender.OTHER,
                LocalDate.of(2024, 4, 1), null, null, null, null, null,
                null, null, null, null, List.of(), null, null)));
    }

    private StudentDetail enrolledStudent(String first) {
        StudentDetail admitted = student(first);
        as(() -> enrollments.enrol(new EnrollmentRequest(admitted.id(), section.id(), null, null)));
        return admitted;
    }

    private MarkAttendanceResponse mark(LocalDate date, boolean override,
                                        StudentAttendanceEntry... entries) {
        return as(() -> attendance.mark(
                new MarkAttendanceRequest(section.id(), date, List.of(entries), override)));
    }

    private static StudentAttendanceEntry entry(StudentDetail who, AttendanceStatus status) {
        return new StudentAttendanceEntry(who.id(), status, null);
    }

    // =====================================================================

    @Nested
    @DisplayName("Marking")
    class Marking {

        @Test
        @DisplayName("records a register and tallies the statuses")
        void marksARegister() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            StudentDetail bilal = enrolledStudent("Bilal");

            MarkAttendanceResponse result = mark(MONDAY, false,
                    entry(ayesha, AttendanceStatus.PRESENT),
                    entry(bilal, AttendanceStatus.ABSENT));

            assertThat(result.created()).isEqualTo(2);
            assertThat(result.updated()).isZero();
            assertThat(result.present()).isEqualTo(1);
            assertThat(result.absent()).isEqualTo(1);
        }

        @Test
        @DisplayName("ATT-3: re-submitting updates in place and never duplicates")
        void markingIsIdempotent() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            MarkAttendanceResponse first = mark(MONDAY, false,
                    entry(ayesha, AttendanceStatus.PRESENT));
            MarkAttendanceResponse second = mark(MONDAY, false,
                    entry(ayesha, AttendanceStatus.ABSENT));

            assertThat(first.created()).isEqualTo(1);
            assertThat(first.updated()).isZero();

            // The second submission touched the same row.
            assertThat(second.created()).isZero();
            assertThat(second.updated()).isEqualTo(1);

            // And the register shows one day, with the corrected status.
            AttendanceSummaryResponse summary = as(() ->
                    attendance.summary(ayesha.id(), MONDAY, MONDAY));
            assertThat(summary.countedDays()).isEqualTo(1);
            assertThat(summary.absentDays()).isEqualTo(1);
            assertThat(summary.presentDays()).isZero();
        }

        @Test
        @DisplayName("submitting the same register ten times still yields one row per student")
        void repeatedSubmissionsDoNotAccumulate() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            for (int i = 0; i < 10; i++) {
                mark(MONDAY, false, entry(ayesha, AttendanceStatus.PRESENT));
            }

            // If ATT-4 were not enforced this would be 10.
            assertThat(as(() -> attendance.summary(ayesha.id(), MONDAY, MONDAY)).countedDays())
                    .isEqualTo(1);
        }

        @Test
        @DisplayName("a student not in this section cannot be marked")
        void rejectsForeignStudent() {
            StudentDetail enrolled = enrolledStudent("Ayesha");
            // Admitted but never enrolled here.
            StudentDetail outsider = student("Outsider");

            assertThatThrownBy(() -> mark(MONDAY, false,
                    entry(enrolled, AttendanceStatus.PRESENT),
                    entry(outsider, AttendanceStatus.PRESENT)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not enrolled");
        }

        @Test
        @DisplayName("the same student twice in one register is rejected")
        void rejectsDuplicateStudent() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            // Otherwise the last entry silently wins and the teacher never
            // learns which status was recorded.
            assertThatThrownBy(() -> mark(MONDAY, false,
                    entry(ayesha, AttendanceStatus.PRESENT),
                    entry(ayesha, AttendanceStatus.ABSENT)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("twice");
        }

        @Test
        @DisplayName("a section with nobody enrolled has no register to mark")
        void rejectsEmptySection() {
            StudentDetail ghost = student("Ghost");

            assertThatThrownBy(() -> mark(MONDAY, false, entry(ghost, AttendanceStatus.PRESENT)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("no enrolled students");
        }

        @Test
        @DisplayName("remarks are stored and updated alongside the status")
        void keepsRemarks() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            as(() -> attendance.mark(new MarkAttendanceRequest(
                    section.id(), MONDAY,
                    List.of(new StudentAttendanceEntry(ayesha.id(), AttendanceStatus.ABSENT, "Sick")),
                    false)));

            AttendanceRosterResponse roster = as(() -> attendance.roster(section.id(), MONDAY));
            assertThat(roster.students()).singleElement()
                    .satisfies(e -> {
                        assertThat(e.status()).isEqualTo(AttendanceStatus.ABSENT);
                        assertThat(e.remarks()).isEqualTo("Sick");
                    });
        }
    }

    @Nested
    @DisplayName("Date rules (ATT-5)")
    class DateRules {

        @Test
        @DisplayName("a future date is refused")
        void rejectsFutureDate() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            assertThatThrownBy(() -> mark(LocalDate.now().plusDays(1), false,
                    entry(ayesha, AttendanceStatus.PRESENT)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("future");
        }

        @Test
        @DisplayName("a future date cannot be forced even with override")
        void futureDateIsNotOverridable() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            // Attendance is a record of what happened. There is no permission
            // level at which recording tomorrow makes sense.
            assertThatThrownBy(() -> mark(LocalDate.now().plusDays(1), true,
                    entry(ayesha, AttendanceStatus.PRESENT)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("future");
        }

        @Test
        @DisplayName("a non-working day is refused")
        void rejectsNonWorkingDay() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            // Sunday is outside the default Monday-Saturday working week.
            assertThatThrownBy(() -> mark(SUNDAY, false, entry(ayesha, AttendanceStatus.PRESENT)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not a working day");
        }

        @Test
        @DisplayName("a declared holiday is refused")
        void rejectsHoliday() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            as(() -> calendar.createHoliday(
                    new HolidayRequest(MONDAY, "Founder's Day", HolidayType.SCHOOL, null)));

            assertThatThrownBy(() -> mark(MONDAY, false, entry(ayesha, AttendanceStatus.PRESENT)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("holiday");
        }

        @Test
        @DisplayName("override is refused while the school has overrides disabled")
        void overrideNeedsTheSchoolSwitch() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            as(() -> calendar.createHoliday(
                    new HolidayRequest(MONDAY, "Founder's Day", HolidayType.SCHOOL, null)));

            // Overrides are off by default, so even an admin asking for one
            // is refused until the school turns them on.
            assertThatThrownBy(() -> mark(MONDAY, true, entry(ayesha, AttendanceStatus.PRESENT)))
                    .isInstanceOf(BusinessRuleException.class);
        }

        @Test
        @DisplayName("an admin can mark a holiday once the school enables overrides")
        void overrideWorksWhenEnabled() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            enableOverrides();
            as(() -> calendar.createHoliday(
                    new HolidayRequest(MONDAY, "Founder's Day", HolidayType.SCHOOL, null)));

            MarkAttendanceResponse result =
                    mark(MONDAY, true, entry(ayesha, AttendanceStatus.PRESENT));

            assertThat(result.created()).isEqualTo(1);
        }

        @Test
        @DisplayName("marking a holiday without asking for an override still fails")
        void overrideMustBeRequested() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            enableOverrides();
            as(() -> calendar.createHoliday(
                    new HolidayRequest(MONDAY, "Founder's Day", HolidayType.SCHOOL, null)));

            assertThatThrownBy(() -> mark(MONDAY, false, entry(ayesha, AttendanceStatus.PRESENT)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("override");
        }

        @Test
        @DisplayName("changing the working week changes what is markable")
        void workingDaysAreConfigurable() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            // A Friday-Saturday weekend, as is normal in much of the target
            // market. Sunday becomes a working day.
            as(() -> calendar.updateSettings(new AttendanceSettingsRequest(
                    Set.of(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY),
                    new BigDecimal("75.00"), false, false)));

            assertThat(mark(SUNDAY, false, entry(ayesha, AttendanceStatus.PRESENT)).created())
                    .isEqualTo(1);
        }

        @Test
        @DisplayName("two holidays cannot be declared for one school-wide date")
        void rejectsDuplicateHoliday() {
            as(() -> calendar.createHoliday(
                    new HolidayRequest(MONDAY, "Founder's Day", HolidayType.SCHOOL, null)));

            assertThatThrownBy(() -> as(() -> calendar.createHoliday(
                    new HolidayRequest(MONDAY, "Another", HolidayType.PUBLIC, null))))
                    .isInstanceOf(DuplicateResourceException.class);
        }

        private void enableOverrides() {
            as(() -> calendar.updateSettings(new AttendanceSettingsRequest(
                    Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
                    new BigDecimal("75.00"), false, true)));
        }
    }

    @Nested
    @DisplayName("Roster")
    class Roster {

        @Test
        @DisplayName("an unmarked register has null statuses, not a default of present")
        void unmarkedIsNull() {
            enrolledStudent("Ayesha");

            AttendanceRosterResponse roster = as(() -> attendance.roster(section.id(), MONDAY));

            // Defaulting to PRESENT would let a teacher submit an untouched
            // register and record a full house they never checked.
            assertThat(roster.alreadyMarked()).isFalse();
            assertThat(roster.students()).singleElement()
                    .satisfies(e -> assertThat(e.status()).isNull());
        }

        @Test
        @DisplayName("ATT-3: the roster comes back pre-filled after marking")
        void prefillsExistingMarks() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            StudentDetail bilal = enrolledStudent("Bilal");
            mark(MONDAY, false,
                    entry(ayesha, AttendanceStatus.PRESENT),
                    entry(bilal, AttendanceStatus.ABSENT));

            AttendanceRosterResponse roster = as(() -> attendance.roster(section.id(), MONDAY));

            assertThat(roster.alreadyMarked()).isTrue();
            assertThat(roster.students()).hasSize(2)
                    .extracting(e -> e.studentName() + "=" + e.status())
                    .containsExactlyInAnyOrder("Ayesha Pupil=PRESENT", "Bilal Pupil=ABSENT");
        }

        @Test
        @DisplayName("the roster explains why a blocked date cannot be marked")
        void explainsBlockedDates() {
            enrolledStudent("Ayesha");

            AttendanceRosterResponse roster = as(() -> attendance.roster(section.id(), SUNDAY));

            assertThat(roster.markable()).isFalse();
            assertThat(roster.blockedReason()).contains("not a working day");
        }

        @Test
        @DisplayName("a transferred student leaves the roster of the section they left")
        void followsEnrolment() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            SectionResponse sectionB = as(() -> structure.createSection(
                    grade.id(), new SectionRequest("B", 40, null)));

            var enrolment = as(() -> enrollments.currentFor(ayesha.id()));
            as(() -> enrollments.transfer(enrolment.id(),
                    new com.schoolmanagement.people.enrollment.dto.TransferRequest(
                            sectionB.id(), null)));

            assertThat(as(() -> attendance.roster(section.id(), MONDAY)).students()).isEmpty();
            assertThat(as(() -> attendance.roster(sectionB.id(), MONDAY)).students()).hasSize(1);
        }
    }

    @Nested
    @DisplayName("Register and percentages (ATT-6, ATT-7)")
    class RegisterAndPercentages {

        @Test
        @DisplayName("the monthly grid has one cell per day per student")
        void buildsTheGrid() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            mark(MONDAY, false, entry(ayesha, AttendanceStatus.PRESENT));
            mark(TUESDAY, false, entry(ayesha, AttendanceStatus.ABSENT));

            RegisterResponse register = as(() ->
                    attendance.register(section.id(), MONDAY, TUESDAY));

            assertThat(register.dates()).containsExactly(MONDAY, TUESDAY);
            assertThat(register.rows()).singleElement().satisfies(row -> {
                assertThat(row.days()).hasSize(2);
                assertThat(row.days().get(0).status()).isEqualTo(AttendanceStatus.PRESENT);
                assertThat(row.days().get(1).status()).isEqualTo(AttendanceStatus.ABSENT);
                assertThat(row.percentage()).isEqualTo("50.00");
            });
        }

        @Test
        @DisplayName("a half day counts as 0.5, not as a whole day")
        void halfDayIsWeighted() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            mark(MONDAY, false, entry(ayesha, AttendanceStatus.HALF_DAY));

            // 0.5 of 1 counted day.
            assertThat(as(() -> attendance.summary(ayesha.id(), MONDAY, MONDAY)).percentage())
                    .isEqualTo("50.00");
        }

        @Test
        @DisplayName("LATE counts as attending")
        void lateCountsAsPresent() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            mark(MONDAY, false, entry(ayesha, AttendanceStatus.LATE));

            assertThat(as(() -> attendance.summary(ayesha.id(), MONDAY, MONDAY)).percentage())
                    .isEqualTo("100.00");
        }

        @Test
        @DisplayName("EXCUSED is excluded from both sides of the percentage")
        void excusedIsNeutral() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            mark(MONDAY, false, entry(ayesha, AttendanceStatus.PRESENT));
            mark(TUESDAY, false, entry(ayesha, AttendanceStatus.EXCUSED));

            AttendanceSummaryResponse summary = as(() ->
                    attendance.summary(ayesha.id(), MONDAY, TUESDAY));

            // Authorised leave should neither reward nor punish: one present
            // day out of one counted day is still 100%.
            assertThat(summary.excusedDays()).isEqualTo(1);
            assertThat(summary.countedDays()).isEqualTo(1);
            assertThat(summary.percentage()).isEqualTo("100.00");
        }

        @Test
        @DisplayName("the percentage matches a hand-computed value")
        void matchesHandComputedValue() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            // Runs over the PREVIOUS week so every date stays in the past.
            // Monday 7th to Saturday 12th are all working days under the
            // default Monday-Saturday week; Sunday 13th is skipped and the
            // seventh day is Monday 14th.
            //
            // 3 present + 1 late = 4.0, 1 half = 0.5, 2 absent = 0.
            // 4.5 earned over 7 counted days = 64.2857.. -> 64.29
            mark(PREVIOUS_MONDAY, false, entry(ayesha, AttendanceStatus.PRESENT));
            mark(PREVIOUS_MONDAY.plusDays(1), false, entry(ayesha, AttendanceStatus.PRESENT));
            mark(PREVIOUS_MONDAY.plusDays(2), false, entry(ayesha, AttendanceStatus.PRESENT));
            mark(PREVIOUS_MONDAY.plusDays(3), false, entry(ayesha, AttendanceStatus.LATE));
            mark(PREVIOUS_MONDAY.plusDays(4), false, entry(ayesha, AttendanceStatus.HALF_DAY));
            mark(PREVIOUS_MONDAY.plusDays(5), false, entry(ayesha, AttendanceStatus.ABSENT));
            mark(MONDAY, false, entry(ayesha, AttendanceStatus.ABSENT));

            AttendanceSummaryResponse summary = as(() ->
                    attendance.summary(ayesha.id(), PREVIOUS_MONDAY, MONDAY));

            assertThat(summary.countedDays()).isEqualTo(7);
            assertThat(summary.percentage()).isEqualTo("64.29");
        }

        @Test
        @DisplayName("a student with no marks is not flagged as below minimum")
        void noRecordsIsNotBelowMinimum() {
            StudentDetail ayesha = enrolledStudent("Ayesha");

            AttendanceSummaryResponse summary = as(() ->
                    attendance.summary(ayesha.id(), MONDAY, TUESDAY));

            // Nothing to judge. Flagging them would be noise.
            assertThat(summary.countedDays()).isZero();
            assertThat(summary.belowMinimum()).isFalse();
        }

        @Test
        @DisplayName("a student below the school threshold is flagged")
        void flagsBelowMinimum() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            mark(MONDAY, false, entry(ayesha, AttendanceStatus.ABSENT));
            mark(TUESDAY, false, entry(ayesha, AttendanceStatus.PRESENT));

            // 50% against the default 75% threshold.
            assertThat(as(() -> attendance.summary(ayesha.id(), MONDAY, TUESDAY)).belowMinimum())
                    .isTrue();
        }

        @Test
        @DisplayName("the register marks holidays and non-working days as non-working")
        void gridMarksNonWorkingDays() {
            enrolledStudent("Ayesha");
            as(() -> calendar.createHoliday(
                    new HolidayRequest(TUESDAY, "Founder's Day", HolidayType.SCHOOL, null)));

            RegisterResponse register = as(() ->
                    attendance.register(section.id(), SUNDAY, TUESDAY));

            assertThat(register.rows()).singleElement().satisfies(row -> {
                assertThat(row.days().get(0).working()).as("Sunday").isFalse();
                assertThat(row.days().get(1).working()).as("Monday").isTrue();
                assertThat(row.days().get(2).working()).as("Tuesday holiday").isFalse();
                assertThat(row.days().get(2).holiday()).isTrue();
            });
            // Monday alone.
            assertThat(register.schoolDays()).isEqualTo(1);
        }

        @Test
        @DisplayName("an inverted date range is rejected")
        void rejectsInvertedRange() {
            assertThatThrownBy(() -> as(() ->
                    attendance.register(section.id(), TUESDAY, MONDAY)))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("start date");
        }

        @Test
        @DisplayName("an absurdly long range is rejected")
        void rejectsHugeRange() {
            assertThatThrownBy(() -> as(() ->
                    attendance.register(section.id(), MONDAY, MONDAY.plusYears(2))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("cannot exceed");
        }
    }

    @Nested
    @DisplayName("Outstanding registers")
    class SectionStatus {

        @Test
        @DisplayName("reports which sections have been marked and which have not")
        void reportsProgress() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            SectionResponse sectionB = as(() -> structure.createSection(
                    grade.id(), new SectionRequest("B", 40, null)));

            mark(MONDAY, false, entry(ayesha, AttendanceStatus.PRESENT));

            List<PendingSectionResponse> status = as(() -> attendance.sectionStatus(MONDAY));

            assertThat(status).hasSize(2);
            assertThat(status).filteredOn(PendingSectionResponse::marked)
                    .singleElement()
                    .satisfies(s -> {
                        assertThat(s.sectionId()).isEqualTo(section.id());
                        assertThat(s.markedCount()).isEqualTo(1);
                        assertThat(s.enrolledStudents()).isEqualTo(1);
                    });
            assertThat(status).filteredOn(s -> !s.marked())
                    .singleElement()
                    .satisfies(s -> assertThat(s.sectionId()).isEqualTo(sectionB.id()));
        }
    }

    @Nested
    @DisplayName("Section authorisation (ATT-9)")
    class SectionAuthorisation {

        /**
         * Hires a teacher with a real TEACHER login and returns their user id.
         *
         * <p>Goes through the staff service so the login, the role and the
         * staff-to-user link are created exactly as production creates them.
         * A hand-built user would not be linked to a staff record, and that
         * lookup is precisely what is under test here.
         */
        private Long hireTeacherWithLogin(String firstName) {
            String email = firstName.toLowerCase()
                    + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test";

            as(() -> staffService.hire(new StaffRequest(
                    firstName, "Teacher", Gender.FEMALE, "+923001234567", "Teacher",
                    StaffType.TEACHING, LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20),
                    null, null, null, null, null, "Mathematics", "MSc", 8,
                    new BigDecimal("75000.00"),
                    new CreateLoginRequest(email, "TeacherPass12345", "TEACHER"))));

            return as(() -> userRepository.findAllByEmail(email)).getFirst().getId();
        }

        private UUID teacherStaffId() {
            return as(() -> staffService.listAvailableTeachers()).getFirst().id();
        }

        @Test
        @DisplayName("a teacher assigned to no section cannot mark it")
        void unassignedTeacherIsRefused() {
            enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacherWithLogin("Hina");

            signInAsExisting(teacherUserId);

            // Every teacher holds attendance:mark, so @PreAuthorize alone
            // would have let this through. This is the check that stops one
            // teacher marking another teacher's register.
            assertThatThrownBy(() -> as(() -> attendance.roster(section.id(), MONDAY)))
                    .isInstanceOf(AttendanceAuthorizer.AttendanceAccessDeniedException.class);
        }

        @Test
        @DisplayName("the class teacher of a section may mark it")
        void classTeacherMayMark() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacherWithLogin("Sana");

            UUID staffId = teacherStaffId();
            as(() -> structure.updateSection(section.id(),
                    new SectionRequest("A", 40, staffId)));

            signInAsExisting(teacherUserId);

            // The form tutor owns the morning register even for periods they
            // do not personally teach.
            assertThat(as(() -> attendance.roster(section.id(), MONDAY)).students()).hasSize(1);
            assertThat(as(() -> attendance.mark(new MarkAttendanceRequest(
                    section.id(), MONDAY,
                    List.of(new StudentAttendanceEntry(ayesha.id(), AttendanceStatus.PRESENT, null)),
                    false))).created()).isEqualTo(1);
        }

        @Test
        @DisplayName("a teacher assigned a subject in the section may mark it")
        void subjectTeacherMayMark() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacherWithLogin("Sana");
            UUID staffId = teacherStaffId();

            var maths = as(() -> structure.createSubject(
                    new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
            as(() -> structure.addSubjectToClass(grade.id(),
                    new ClassSubjectRequest(maths.id(), 100, 40, false)));
            as(() -> assignmentService.assign(
                    new TeacherAssignmentRequest(staffId, section.id(), maths.id())));

            signInAsExisting(teacherUserId);

            assertThat(as(() -> attendance.mark(new MarkAttendanceRequest(
                    section.id(), MONDAY,
                    List.of(new StudentAttendanceEntry(ayesha.id(), AttendanceStatus.PRESENT, null)),
                    false))).created()).isEqualTo(1);
        }

        @Test
        @DisplayName("removing the assignment revokes the ability to mark")
        void revokingTheAssignmentRevokesAccess() {
            enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacherWithLogin("Sana");
            UUID staffId = teacherStaffId();

            var maths = as(() -> structure.createSubject(
                    new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
            as(() -> structure.addSubjectToClass(grade.id(),
                    new ClassSubjectRequest(maths.id(), 100, 40, false)));
            var assignment = as(() -> assignmentService.assign(
                    new TeacherAssignmentRequest(staffId, section.id(), maths.id())));

            signInAsExisting(teacherUserId);
            assertThat(as(() -> attendance.roster(section.id(), MONDAY)).students()).hasSize(1);

            actAsAdmin();
            as(() -> {
                assignmentService.unassign(assignment.id());
                return null;
            });

            signInAsExisting(teacherUserId);
            assertThatThrownBy(() -> as(() -> attendance.roster(section.id(), MONDAY)))
                    .isInstanceOf(AttendanceAuthorizer.AttendanceAccessDeniedException.class);
        }

        @Test
        @DisplayName("a teacher cannot use an override even where an admin could")
        void teacherCannotOverride() {
            StudentDetail ayesha = enrolledStudent("Ayesha");
            Long teacherUserId = hireTeacherWithLogin("Sana");
            UUID staffId = teacherStaffId();
            as(() -> structure.updateSection(section.id(),
                    new SectionRequest("A", 40, staffId)));

            as(() -> calendar.updateSettings(new AttendanceSettingsRequest(
                    Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
                    new BigDecimal("75.00"), false, true)));
            as(() -> calendar.createHoliday(
                    new HolidayRequest(MONDAY, "Founders Day", HolidayType.SCHOOL, null)));

            signInAsExisting(teacherUserId);

            // The teacher owns this register, but overriding the calendar is
            // an administrator's call, not a way around the rule.
            assertThatThrownBy(() -> as(() -> attendance.mark(new MarkAttendanceRequest(
                    section.id(), MONDAY,
                    List.of(new StudentAttendanceEntry(ayesha.id(), AttendanceStatus.PRESENT, null)),
                    true))))
                    .isInstanceOf(AttendanceAuthorizer.AttendanceAccessDeniedException.class);
        }

        @Test
        @DisplayName("with no authenticated user at all, marking is refused")
        void anonymousIsRefused() {
            enrolledStudent("Ayesha");
            SecurityContextHolder.clearContext();

            assertThatThrownBy(() -> as(() -> attendance.roster(section.id(), MONDAY)))
                    .isInstanceOf(AttendanceAuthorizer.AttendanceAccessDeniedException.class);
        }
    }
}
