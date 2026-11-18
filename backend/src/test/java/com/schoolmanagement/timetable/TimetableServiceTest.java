package com.schoolmanagement.timetable;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.ClassSubjectRequest;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.academics.dto.SubjectRequest;
import com.schoolmanagement.academics.dto.SubjectResponse;
import com.schoolmanagement.academics.subject.SubjectType;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.assignment.TeacherAssignmentService;
import com.schoolmanagement.people.assignment.dto.TeacherAssignmentRequest;
import com.schoolmanagement.people.staff.StaffService;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.staff.dto.CreateLoginRequest;
import com.schoolmanagement.people.staff.dto.StaffRequest;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import com.schoolmanagement.timetable.dto.PeriodSlotRequest;
import com.schoolmanagement.timetable.dto.PeriodSlotResponse;
import com.schoolmanagement.timetable.dto.TimetableEntryRequest;
import com.schoolmanagement.timetable.dto.TimetableEntryResponse;
import com.schoolmanagement.timetable.dto.TimetableGridResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Period slots, the weekly grid, and the double-booking rule.
 *
 * <p>Not {@code @Transactional}: the tenant is resolved when a Hibernate
 * Session opens, so each scenario runs in its own transaction with the tenant
 * already set -- the same arrangement the other phase suites use.
 *
 * <p>Scenarios run as a real persisted SCHOOL_ADMIN, so permissions come from
 * the V3 seed rather than a fabricated set.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Timetable")
class TimetableServiceTest {

    @Autowired private TimetableService timetable;
    @Autowired private PeriodSlotService periods;
    @Autowired private AcademicStructureService academics;
    @Autowired private StaffService staffService;
    @Autowired private TeacherAssignmentService assignments;
    @Autowired private TimetableEntryRepository entryRepository;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private TimetableController controller;
    @Autowired private com.schoolmanagement.people.staff.StaffRepository staffRepository;

    @PersistenceContext private EntityManager entityManager;

    private Long schoolId;
    private ClassResponse grade;
    private SectionResponse sectionA;
    private SectionResponse sectionB;
    private SubjectResponse maths;
    private SubjectResponse science;

    /** Monday, which is a working day under the default Monday-Saturday week. */
    private static final short MONDAY = (short) DayOfWeek.MONDAY.getValue();

    @BeforeEach
    void setUpSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();

        schoolId = transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(
                    new School("Timetable " + u, "TT" + u, "tt" + u, premium)).getId();
        });

        as(() -> sessionRepository.save(new AcademicSession(
                "2026-2027", LocalDate.of(2026, 4, 1), LocalDate.of(2027, 3, 31), true)));

        signInAs("SCHOOL_ADMIN", "admin");

        grade = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        sectionA = as(() -> academics.createSection(grade.id(), new SectionRequest("A", 40, null)));
        sectionB = as(() -> academics.createSection(grade.id(), new SectionRequest("B", 40, null)));

        maths = as(() -> academics.createSubject(
                new SubjectRequest("Mathematics", "MATH", SubjectType.CORE)));
        science = as(() -> academics.createSubject(
                new SubjectRequest("Science", "SCI", SubjectType.CORE)));

        as(() -> academics.addSubjectToClass(grade.id(),
                new ClassSubjectRequest(maths.id(), 100, 40, false)));
        as(() -> academics.addSubjectToClass(grade.id(),
                new ClassSubjectRequest(science.id(), 100, 40, false)));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // =====================================================================
    // The bell schedule (TTB-1)
    // =====================================================================

    @Nested
    @DisplayName("Period slots")
    class PeriodSlots {

        @Test
        @DisplayName("slots come back in bell order, not in the order they were created")
        void orderedByClock() {
            slot(2, "09:00", "09:40");
            slot(1, "08:00", "08:40");
            PeriodSlotResponse breakSlot = breakSlot(3, "09:40", "10:00");

            assertThat(as(() -> periods.list()))
                    .extracting(PeriodSlotResponse::startTime)
                    .containsExactly(
                            LocalTime.of(8, 0), LocalTime.of(9, 0), LocalTime.of(9, 40));

            // A break carries its own display name, so a grid can tell it
            // apart from an unassigned period.
            assertThat(breakSlot.displayName()).isEqualTo("Break");
            assertThat(breakSlot.breakSlot()).isTrue();
        }

        @Test
        @DisplayName("a period with no label reads as \"Period N\"")
        void unlabelledSlotsNameThemselves() {
            assertThat(slot(1, "08:00", "08:40").displayName()).isEqualTo("Period 1");
        }

        @Test
        @DisplayName("overlapping periods are refused, naming both")
        void overlapsAreRefused() {
            slot(1, "08:00", "08:40");

            assertThatThrownBy(() -> slot(2, "08:30", "09:10"))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("overlaps");
        }

        @Test
        @DisplayName("periods that merely touch do not overlap")
        void touchingEndsAreFine() {
            slot(1, "08:00", "08:40");
            // 08:40 to 08:40 is a normal bell schedule, not a clash.
            assertThat(slot(2, "08:40", "09:20")).isNotNull();
        }

        @Test
        @DisplayName("a duplicate period number is refused")
        void periodNumbersAreUnique() {
            slot(1, "08:00", "08:40");

            assertThatThrownBy(() -> slot(1, "10:00", "10:40"))
                    .isInstanceOf(DuplicateResourceException.class);
        }

        @Test
        @DisplayName("a period that ends before it starts is refused")
        void timesMustBeOrdered() {
            assertThatThrownBy(() -> slot(1, "09:00", "08:00"))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("end after it starts");
        }

        @Test
        @DisplayName("a period in use cannot be deleted, and says how many lessons use it")
        void slotsInUseAreProtected() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            schedule(sectionA, MONDAY, first, maths, null);

            assertThatThrownBy(() -> as(() -> {
                periods.delete(first.id());
                return null;
            }))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("1 scheduled lesson");

            // And the response says so before the user tries.
            assertThat(as(() -> periods.list()).getFirst().inUse()).isTrue();
        }

        @Test
        @DisplayName("an unused period can be deleted")
        void unusedSlotsCanGo() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");

            as(() -> {
                periods.delete(first.id());
                return null;
            });
            assertThat(as(() -> periods.list())).isEmpty();
        }
    }

    // =====================================================================
    // Scheduling (TTB-2)
    // =====================================================================

    @Nested
    @DisplayName("Scheduling")
    class Scheduling {

        @Test
        @DisplayName("a lesson can be scheduled before anyone is assigned to teach it")
        void unstaffedLessonsAreAllowed() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");

            TimetableEntryResponse entry = schedule(sectionA, MONDAY, first, maths, null);

            assertThat(entry.staffId()).isNull();
            assertThat(entry.subjectName()).isEqualTo("Mathematics");
            assertThat(as(() -> timetable.forSection(sectionA.id())).unstaffed()).isEqualTo(1);
        }

        @Test
        @DisplayName("a teacher must already be assigned the subject for that section")
        void schedulingRequiresTheAssignment() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            UUID teacher = teacher("Ada");

            // Hired, teaching staff, but not assigned Maths to 5A.
            assertThatThrownBy(() -> schedule(sectionA, MONDAY, first, maths, teacher))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not assigned to teach");

            assign(teacher, sectionA, maths);
            assertThat(schedule(sectionA, MONDAY, first, maths, teacher).staffName())
                    .isEqualTo("Ada Teacher");
        }

        @Test
        @DisplayName("being assigned another subject is not enough")
        void theAssignmentMustMatchTheSubject() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            UUID teacher = teacher("Ada");
            assign(teacher, sectionA, science);

            assertThatThrownBy(() -> schedule(sectionA, MONDAY, first, maths, teacher))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not assigned to teach");
        }

        @Test
        @DisplayName("a subject the class does not study cannot be scheduled")
        void subjectMustBeInTheCurriculum() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            SubjectResponse art = as(() -> academics.createSubject(
                    new SubjectRequest("Art", "ART", SubjectType.ELECTIVE)));

            // Art exists, but was never added to Grade 5's curriculum. Same
            // guard teacher assignment and exam scheduling use.
            assertThatThrownBy(() -> schedule(sectionA, MONDAY, first, art, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not one of Grade 5's subjects");
        }

        @Test
        @DisplayName("a break cannot hold a lesson")
        void breaksAreNotLessonSlots() {
            PeriodSlotResponse morningBreak = breakSlot(1, "10:00", "10:20");

            assertThatThrownBy(() -> schedule(sectionA, MONDAY, morningBreak, maths, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("is a break");
        }

        @Test
        @DisplayName("a day the school does not work is refused")
        void nonWorkingDaysAreRefused() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            short sunday = (short) DayOfWeek.SUNDAY.getValue();

            // The default working week is Monday to Saturday.
            assertThatThrownBy(() -> schedule(sectionA, sunday, first, maths, null))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("not a working day");
        }

        @Test
        @DisplayName("a section cannot have two lessons in the same slot")
        void oneLessonPerSectionPerSlot() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            schedule(sectionA, MONDAY, first, maths, null);

            assertThatThrownBy(() -> schedule(sectionA, MONDAY, first, science, null))
                    .isInstanceOf(DuplicateResourceException.class)
                    .hasMessageContaining("already has a lesson");
        }

        @Test
        @DisplayName("a lesson cannot be moved to another section")
        void sectionIsFixed() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            TimetableEntryResponse entry = schedule(sectionA, MONDAY, first, maths, null);

            assertThatThrownBy(() -> as(() -> timetable.update(entry.id(),
                    new TimetableEntryRequest(sectionB.id(), MONDAY, first.id(),
                            maths.id(), null, null))))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessageContaining("cannot be moved to another section");
        }

        @Test
        @DisplayName("clearing a slot frees it for reuse")
        void deletingFreesTheSlot() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            TimetableEntryResponse entry = schedule(sectionA, MONDAY, first, maths, null);

            as(() -> {
                timetable.delete(entry.id());
                return null;
            });

            // Hard delete, so the unique constraint no longer sees it. A
            // tombstone would keep the slot occupied forever.
            assertThat(schedule(sectionA, MONDAY, first, science, null)).isNotNull();
            assertThat(as(() -> timetable.forSection(sectionA.id())).entries())
                    .extracting(TimetableEntryResponse::subjectName)
                    .containsExactly("Science");
        }

        @Test
        @DisplayName("an unknown entry is 404")
        void unknownEntry() {
            assertThatThrownBy(() -> as(() -> {
                timetable.delete(UUID.randomUUID());
                return null;
            })).isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // =====================================================================
    // TTB-3 -- the rule this phase exists for
    // =====================================================================

    @Nested
    @DisplayName("Double-booking (TTB-3)")
    class DoubleBooking {

        @Test
        @DisplayName("the same teacher cannot take two sections in one slot, and the clash is named")
        void teacherCannotBeInTwoPlaces() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            UUID teacher = teacher("Ada");
            assign(teacher, sectionA, maths);
            assign(teacher, sectionB, maths);

            schedule(sectionA, MONDAY, first, maths, teacher);

            assertThatThrownBy(() -> schedule(sectionB, MONDAY, first, maths, teacher))
                    .isInstanceOf(DuplicateResourceException.class)
                    .hasMessageContaining("Ada Teacher is already teaching")
                    // The message names where they already are, which is the
                    // only thing that makes it actionable.
                    .hasMessageContaining("Grade 5 - A")
                    .hasMessageContaining("MONDAY");
        }

        @Test
        @DisplayName("the same teacher in a different slot is fine")
        void differentSlotsAreFine() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            PeriodSlotResponse second = slot(2, "08:45", "09:25");
            UUID teacher = teacher("Ada");
            assign(teacher, sectionA, maths);
            assign(teacher, sectionB, maths);

            schedule(sectionA, MONDAY, first, maths, teacher);
            assertThat(schedule(sectionB, MONDAY, second, maths, teacher)).isNotNull();
        }

        @Test
        @DisplayName("unstaffed lessons may share a slot across sections")
        void nullTeachersDoNotCollide() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");

            // uq_teacher_slot is partial on staff_id IS NOT NULL, so any
            // number of unstaffed periods may share a slot.
            schedule(sectionA, MONDAY, first, maths, null);
            assertThat(schedule(sectionB, MONDAY, first, science, null)).isNotNull();
        }

        @Test
        @DisplayName("the DATABASE enforces it: raw SQL bypassing the service is still refused")
        void theRuleIsInTheIndexNotTheService() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            UUID teacher = teacher("Ada");
            assign(teacher, sectionA, maths);
            schedule(sectionA, MONDAY, first, maths, teacher);

            // The point of the whole phase. Hibernate, the service and every
            // validation are bypassed; only uq_teacher_slot is left. If this
            // ever passes, two administrators racing each other can put a
            // teacher in two rooms at once.
            assertThatThrownBy(() -> as(() -> entityManager.createNativeQuery("""
                            INSERT INTO timetable_entries
                              (uuid, school_id, session_id, section_id, day_of_week,
                               period_slot_id, subject_id, staff_id,
                               created_at, updated_at, version)
                            SELECT gen_random_uuid(), e.school_id, e.session_id,
                                   (SELECT id FROM sections
                                     WHERE uuid = CAST(:otherSection AS uuid)),
                                   e.day_of_week, e.period_slot_id, e.subject_id, e.staff_id,
                                   NOW(), NOW(), 0
                              FROM timetable_entries e
                             WHERE e.staff_id IS NOT NULL
                            """)
                    .setParameter("otherSection", sectionB.id().toString())
                    .executeUpdate()))
                    .isInstanceOf(Exception.class);

            assertThat(as(() -> entryRepository.count())).isEqualTo(1);
        }
    }

    // =====================================================================
    // Grids (TTB-4)
    // =====================================================================

    /**
     * My timetable (owner, 2026-11-18): the signed-in teacher's own week, found from their account,
     * read-only, with the existing timetable:read permission. A parent or student is refused.
     */
    @Nested
    @DisplayName("My timetable")
    class MyTimetable {

        @Test
        @DisplayName("a teacher sees only their own periods, never another teacher's")
        void ownPeriodsOnly() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            PeriodSlotResponse second = slot(2, "08:45", "09:25");
            UUID ada = teacher("Ada");
            UUID ben = teacher("Ben");
            assign(ada, sectionA, maths);
            assign(ben, sectionB, science);
            schedule(sectionA, MONDAY, first, maths, ada);
            schedule(sectionB, MONDAY, second, science, ben);

            signInAsUser(accountOf(ada));
            TimetableGridResponse mine = TenantContext.runAs(schoolId, () -> controller.mine(currentPrincipal()).getBody());

            assertThat(mine.scope()).isEqualTo(TimetableGridResponse.Scope.TEACHER);
            assertThat(mine.scopeName()).isEqualTo("Ada Teacher");
            assertThat(mine.sessionName()).isEqualTo("2026-2027");
            assertThat(mine.entries()).extracting(TimetableEntryResponse::sectionName).containsExactly("Grade 5 - A");
            assertThat(mine.entries()).extracting(TimetableEntryResponse::subjectName).doesNotContain("Science");

            // Ben, signed in, gets his own and nothing of Ada's: there is no id to ask for hers.
            signInAsUser(accountOf(ben));
            TimetableGridResponse bens = TenantContext.runAs(schoolId, () -> controller.mine(currentPrincipal()).getBody());
            assertThat(bens.scopeName()).isEqualTo("Ben Teacher");
            assertThat(bens.entries()).extracting(TimetableEntryResponse::sectionName).containsExactly("Grade 5 - B");
        }

        @Test
        @DisplayName("another teacher's week by id: the office reads it, a teacher is refused")
        void byIdIsForTheOffice() {
            UUID ben = teacher("Ben");
            signInAs("PRINCIPAL", "head");
            assertThat(TenantContext.runAs(schoolId, () -> controller.forTeacher(ben).getBody()).scopeName()).isEqualTo("Ben Teacher");
            signInAs("SCHOOL_ADMIN", "office");
            assertThat(TenantContext.runAs(schoolId, () -> controller.forTeacher(ben).getBody()).scopeName()).isEqualTo("Ben Teacher");
            signInAsUser(accountOf(teacher("Ada")));
            assertThatThrownBy(() -> TenantContext.runAs(schoolId, () -> controller.forTeacher(ben)))
                    .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        }

        @Test
        @DisplayName("a parent and a student are refused")
        void parentAndStudentRefused() {
            for (String role : new String[] {"PARENT", "STUDENT"}) {
                signInAs(role, role.toLowerCase());
                assertThatThrownBy(() -> TenantContext.runAs(schoolId, () -> controller.mine(currentPrincipal())))
                        .as(role)
                        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
            }
        }

        @Test
        @DisplayName("someone allowed to read timetables but with no staff record gets 'not found'")
        void noStaffRecord() {
            signInAs("SCHOOL_ADMIN", "office");
            assertThatThrownBy(() -> TenantContext.runAs(schoolId, () -> controller.mine(currentPrincipal())))
                    .isInstanceOf(com.schoolmanagement.common.error.ResourceNotFoundException.class);
        }

        /** The login made when the teacher was hired, through their staff record. */
        private Long accountOf(UUID staffId) {
            return as(() -> staffRepository.findByUuid(staffId).orElseThrow().getUser().getId());
        }

        private void signInAsUser(Long userId) {
            UserPrincipal principal = UserPrincipal.from(as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        }

        private UserPrincipal currentPrincipal() {
            return (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        }
    }

    @Nested
    @DisplayName("Grids")
    class Grids {

        @Test
        @DisplayName("a section grid carries the axes and a flat list of lessons")
        void sectionGrid() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            PeriodSlotResponse second = slot(2, "08:45", "09:25");
            schedule(sectionA, MONDAY, first, maths, null);
            schedule(sectionA, MONDAY, second, science, null);

            TimetableGridResponse response = as(() -> timetable.forSection(sectionA.id()));

            assertThat(response.scope()).isEqualTo(TimetableGridResponse.Scope.SECTION);
            assertThat(response.scopeName()).isEqualTo("Grade 5 - A");
            assertThat(response.sessionName()).isEqualTo("2026-2027");
            assertThat(response.slots()).hasSize(2);
            assertThat(response.entries()).hasSize(2);
            // The default working week is Monday to Saturday, not Monday to
            // Friday -- a Friday-Saturday weekend is normal in this market.
            assertThat(response.workingDays()).containsExactly(
                    (short) 1, (short) 2, (short) 3, (short) 4, (short) 5, (short) 6);
        }

        @Test
        @DisplayName("the grid includes breaks, so a gap is distinguishable from a break")
        void breaksAppearInTheAxes() {
            slot(1, "08:00", "08:40");
            breakSlot(2, "08:40", "09:00");

            TimetableGridResponse response = as(() -> timetable.forSection(sectionA.id()));

            assertThat(response.slots())
                    .extracting(PeriodSlotResponse::breakSlot)
                    .containsExactly(false, true);
            // And no lesson occupies the break.
            assertThat(response.entries()).isEmpty();
        }

        @Test
        @DisplayName("a teacher's grid spans every section they teach")
        void teacherGridSpansSections() {
            PeriodSlotResponse first = slot(1, "08:00", "08:40");
            PeriodSlotResponse second = slot(2, "08:45", "09:25");
            UUID teacher = teacher("Ada");
            assign(teacher, sectionA, maths);
            assign(teacher, sectionB, maths);

            schedule(sectionA, MONDAY, first, maths, teacher);
            schedule(sectionB, MONDAY, second, maths, teacher);

            TimetableGridResponse response = as(() -> timetable.forTeacher(teacher));

            assertThat(response.scope()).isEqualTo(TimetableGridResponse.Scope.TEACHER);
            assertThat(response.scopeName()).isEqualTo("Ada Teacher");
            assertThat(response.entries())
                    .extracting(TimetableEntryResponse::sectionName)
                    .containsExactlyInAnyOrder("Grade 5 - A", "Grade 5 - B");
        }

        @Test
        @DisplayName("an empty grid still carries its axes, so the screen can render")
        void emptyGridIsStillUsable() {
            slot(1, "08:00", "08:40");

            TimetableGridResponse response = as(() -> timetable.forSection(sectionA.id()));

            assertThat(response.entries()).isEmpty();
            assertThat(response.slots()).hasSize(1);
            assertThat(response.workingDays()).isNotEmpty();
        }
    }

    // =====================================================================
    // Fixtures
    // =====================================================================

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
            return userRepository.save(user).getId();
        });

        User loaded = as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow());
        UserPrincipal principal = UserPrincipal.from(loaded);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()));
        return userId;
    }

    private PeriodSlotResponse slot(int number, String start, String end) {
        return as(() -> periods.create(new PeriodSlotRequest(
                (short) number, null, LocalTime.parse(start), LocalTime.parse(end), false, null)));
    }

    private PeriodSlotResponse breakSlot(int number, String start, String end) {
        return as(() -> periods.create(new PeriodSlotRequest(
                (short) number, null, LocalTime.parse(start), LocalTime.parse(end), true, null)));
    }

    private TimetableEntryResponse schedule(SectionResponse section, short day,
                                            PeriodSlotResponse slot, SubjectResponse subject,
                                            UUID staffId) {
        return as(() -> timetable.create(new TimetableEntryRequest(
                section.id(), day, slot.id(), subject.id(), staffId, null)));
    }

    /** Hires an active teaching staff member and returns their uuid. */
    private UUID teacher(String firstName) {
        String email = firstName.toLowerCase()
                + "+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test";

        StaffDetail hired = as(() -> staffService.hire(new StaffRequest(
                firstName, "Teacher", Gender.FEMALE, "+923001234567", "Teacher",
                StaffType.TEACHING, LocalDate.of(2020, 4, 1), LocalDate.of(1990, 5, 20),
                null, null, null, null, "Mathematics", "MSc", 8,
                new BigDecimal("75000.00"),
                new CreateLoginRequest(email, "TeacherPass12345", "TEACHER"))));

        return hired.id();
    }

    private void assign(UUID staffId, SectionResponse section, SubjectResponse subject) {
        as(() -> assignments.assign(
                new TeacherAssignmentRequest(staffId, section.id(), subject.id())));
    }
}
