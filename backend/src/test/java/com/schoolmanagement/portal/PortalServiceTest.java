package com.schoolmanagement.portal;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.attendance.dto.AttendanceSummaryResponse;
import com.schoolmanagement.communication.PortalFixture.StudentRef;
import com.schoolmanagement.people.enrollment.EnrollmentService;
import com.schoolmanagement.people.enrollment.EnrollmentStatus;
import com.schoolmanagement.people.enrollment.dto.UpdateEnrollmentStatusRequest;
import com.schoolmanagement.portal.account.PortalAccountService;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.exams.dto.StudentResultResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.portal.dto.PortalChild;
import com.schoolmanagement.portal.dto.PortalDashboard;
import com.schoolmanagement.portal.dto.PortalExam;
import com.schoolmanagement.portal.dto.PortalNotice;
import com.schoolmanagement.portal.dto.PortalPayment;
import com.schoolmanagement.portal.dto.PortalProfile;
import com.schoolmanagement.tenant.TenantContext;
import com.schoolmanagement.timetable.dto.TimetableGridResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.lang.reflect.RecordComponent;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What the portal reads, through the real services, against real PostgreSQL.
 *
 * <p>The numbers here come from the attendance, result, fee and timetable
 * services the staff screens use; these tests check the portal passes them
 * the right student and trims their answers, not that it recomputes them.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Portal reads")
class PortalServiceTest {

    @Autowired private PortalService portal;
    @Autowired private AcademicStructureService academics;
    @Autowired private EnrollmentService enrollments;
    @Autowired private PortalAccountService accounts;
    @Autowired private ApplicationContext context;

    private PortalWorld world;

    @BeforeAll
    void buildWorld() {
        world = new PortalWorld(context);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private <T> T asMother(java.util.function.Supplier<T> read) {
        return world.as(world.school, world.motherUser, read);
    }

    private <T> T asAyesha(java.util.function.Supplier<T> read) {
        return world.as(world.school, world.ayeshaUser, read);
    }

    // =====================================================================
    // Profiles
    // =====================================================================

    @Nested
    @DisplayName("profiles")
    class Profiles {

        @Test
        @DisplayName("list a parent's visible children with this session's class")
        void children() {
            List<PortalChild> children = asMother(() -> portal.children());

            assertThat(children).extracting(PortalChild::id)
                    .containsExactlyInAnyOrder(world.ayesha.uuid(), world.ella.uuid());
            PortalChild ayesha = children.stream().filter(c -> c.id().equals(world.ayesha.uuid())).findFirst().orElseThrow();
            assertThat(ayesha.className()).isEqualTo("Grade 5");
            assertThat(ayesha.sectionName()).isEqualTo("A");
            assertThat(ayesha.relationship()).isEqualTo(Relationship.MOTHER);
        }

        @Test
        @DisplayName("a graduated child stays readable (D7)")
        void graduatedChild() {
            PortalProfile ella = asMother(() -> portal.child(world.ella.uuid()));
            assertThat(ella.status()).isEqualTo(StudentStatus.GRADUATED);
        }

        @Test
        @DisplayName("show the child and the session, and no-one else's contact details")
        void profileIsMinimised() {
            PortalProfile profile = asMother(() -> portal.child(world.ayesha.uuid()));

            assertThat(profile.fullName()).isEqualTo(world.ayesha.name());
            assertThat(profile.sessionName()).isEqualTo("2026-2027");
            assertThat(profile.className()).isEqualTo("Grade 5");
            assertThat(profile.relationship()).isEqualTo(Relationship.MOTHER);

            List<String> fields = Arrays.stream(PortalProfile.class.getRecordComponents())
                    .map(RecordComponent::getName).toList();
            assertThat(fields).doesNotContain("nationalId", "address", "phone", "email",
                    "medicalNotes", "guardians", "bloodGroup");
        }

        @Test
        @DisplayName("a student's own profile has no relationship and no id to supply")
        void studentProfile() {
            PortalProfile me = asAyesha(() -> portal.me());
            assertThat(me.id()).isEqualTo(world.ayesha.uuid());
            assertThat(me.relationship()).isNull();
        }
    }

    // =====================================================================
    // Attendance, results, fees, timetable
    // =====================================================================

    @Nested
    @DisplayName("records")
    class Records {

        @Test
        @DisplayName("attendance is AttendanceService's own summary, over this session by default")
        void attendance() {
            AttendanceSummaryResponse parentView = asMother(() -> portal.childAttendance(world.ayesha.uuid(), null, null));
            AttendanceSummaryResponse studentView = asAyesha(() -> portal.myAttendance(null, null));

            assertThat(parentView.studentId()).isEqualTo(world.ayesha.uuid());
            assertThat(parentView.absentDays()).isEqualTo(1);
            assertThat(parentView.from()).isEqualTo(LocalDate.of(2026, 4, 1));
            assertThat(studentView).as("both sides see the same numbers").isEqualTo(parentView);
        }

        @Test
        @DisplayName("an explicit window outside the absence counts nothing")
        void attendanceWindow() {
            AttendanceSummaryResponse may = asMother(() -> portal.childAttendance(world.ayesha.uuid(),
                    LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31)));
            assertThat(may.absentDays()).isZero();
        }

        @Test
        @DisplayName("only published exams are listed")
        void publishedExamsOnly() {
            List<PortalExam> exams = asMother(() -> portal.childResults(world.ayesha.uuid()));
            assertThat(exams).extracting(PortalExam::id).containsExactly(world.midterm);
            assertThat(asAyesha(() -> portal.myResults())).extracting(PortalExam::id).containsExactly(world.midterm);
        }

        @Test
        @DisplayName("a published result is the child's own, and only theirs")
        void publishedResult() {
            StudentResultResponse result = asMother(() -> portal.childResult(world.ayesha.uuid(), world.midterm));
            assertThat(result.studentId()).isEqualTo(world.ayesha.uuid());
            assertThat(result.totalMarks()).startsWith("72");
            assertThat(result.published()).isTrue();
        }

        @Test
        @DisplayName("an unpublished exam does not exist for a family, parent or student")
        void unpublishedResult() {
            assertThatThrownBy(() -> asMother(() -> portal.childResult(world.ayesha.uuid(), world.finals)))
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> asAyesha(() -> portal.myResult(world.finals)))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("invoices are the child's own")
        void invoices() {
            List<InvoiceSummary> invoices = asMother(() -> portal.childInvoices(world.ayesha.uuid()));
            assertThat(invoices).isNotEmpty();
            assertThat(invoices).allSatisfy(invoice -> assertThat(invoice.studentId()).isEqualTo(world.ayesha.uuid()));
        }

        @Test
        @DisplayName("payments drop the office's own note")
        void paymentsWithoutNotes() {
            List<PortalPayment> payments = asMother(() -> portal.childPayments(world.ayesha.uuid()));
            assertThat(payments).singleElement().satisfies(payment -> {
                assertThat(payment.amount()).isEqualTo("2000.00");
                assertThat(payment.referenceNumber()).isEqualTo("REF-1");
            });
            assertThat(Arrays.stream(PortalPayment.class.getRecordComponents()).map(RecordComponent::getName))
                    .doesNotContain("notes", "allocations", "studentName", "admissionNumber");
            assertThat(payments.toString()).doesNotContain(PortalWorld.OFFICE_NOTE);
        }

        @Test
        @DisplayName("the timetable is the child's own section's")
        void timetable() {
            TimetableGridResponse grid = asMother(() -> portal.childTimetable(world.ayesha.uuid()));
            assertThat(grid.scopeId()).isEqualTo(world.school.sectionA().id().toString());
            assertThat(asAyesha(() -> portal.myTimetable()).scopeId()).isEqualTo(grid.scopeId());
        }
    }

    // =====================================================================
    // Notices and dashboard
    // =====================================================================

    @Nested
    @DisplayName("notices and dashboard")
    class Board {

        @Test
        @DisplayName("a parent sees everyone's, parents', and their visible children's class and section notices")
        void parentBoard() {
            List<String> titles = asMother(() -> portal.notices()).stream().map(PortalNotice::title).toList();

            assertThat(titles).containsExactlyInAnyOrder("N-ALL", "N-PARENTS", "N-GRADE5", "N-SECTION-A");
            // Never: staff, teachers, students' own, another class, a switched-off
            // child's section, a draft, or another school's.
        }

        @Test
        @DisplayName("a student sees everyone's, students', and their own class and section notices")
        void studentBoard() {
            List<String> titles = asAyesha(() -> portal.notices()).stream().map(PortalNotice::title).toList();
            assertThat(titles).containsExactlyInAnyOrder("N-ALL", "N-STUDENTS", "N-GRADE5", "N-SECTION-A");
        }

        @Test
        @DisplayName("a child withdrawn from their class stops bringing that class's notices")
        void withdrawnEnrolmentNarrowsTheBoard() {
            SectionResponse grade6A = world.fixture.as(world.school, () -> academics.createSection(
                    world.grade6.id(), new SectionRequest("A", 40, null)));
            StudentRef gus = world.fixture.enrolled(world.school, "Gus", grade6A);
            world.fixture.alsoGuardianOf(world.school, world.father, gus);
            world.fixture.as(world.school, () -> accounts.setPortalAccess(gus.uuid(), world.father.uuid(), true));

            java.util.function.Supplier<List<String>> board = () -> world.as(world.school, world.fatherUser,
                    () -> portal.notices()).stream().map(PortalNotice::title).toList();
            assertThat(board.get()).contains("N-GRADE6");

            UUID enrolment = world.fixture.as(world.school, () -> enrollments.currentFor(gus.uuid()).id());
            world.fixture.as(world.school, () -> enrollments.changeStatus(enrolment,
                    new UpdateEnrollmentStatusRequest(EnrollmentStatus.WITHDRAWN)));

            assertThat(board.get()).doesNotContain("N-GRADE6").contains("N-ALL", "N-GRADE5");
        }

        @Test
        @DisplayName("another school's parent sees only their own school's board")
        void otherSchoolBoard() {
            List<String> titles = world.as(world.other, world.zaraMotherUser, () -> portal.notices())
                    .stream().map(PortalNotice::title).toList();
            assertThat(titles).containsExactly("N-OTHER-SCHOOL");
        }

        @Test
        @DisplayName("a parent's dashboard has a card per visible child, with the balance due")
        void parentDashboard() {
            PortalDashboard dashboard = asMother(() -> portal.dashboard());

            assertThat(dashboard.viewer()).isEqualTo("PARENT");
            assertThat(dashboard.children()).extracting(PortalDashboard.ChildCard::id)
                    .containsExactlyInAnyOrder(world.ayesha.uuid(), world.ella.uuid());
            PortalDashboard.ChildCard ayesha = dashboard.children().stream()
                    .filter(card -> card.id().equals(world.ayesha.uuid())).findFirst().orElseThrow();
            assertThat(ayesha.balanceDue()).isEqualTo("3000.00");
            assertThat(ayesha.publishedResults()).isEqualTo(1);
            assertThat(ayesha.attendancePercentage()).isNotNull();
            assertThat(dashboard.notices()).isEqualTo(4);
        }

        @Test
        @DisplayName("a student's dashboard is their own card, without fees (D1)")
        void studentDashboard() {
            PortalDashboard dashboard = asAyesha(() -> portal.dashboard());

            assertThat(dashboard.viewer()).isEqualTo("STUDENT");
            assertThat(dashboard.children()).singleElement().satisfies(card -> {
                assertThat(card.id()).isEqualTo(world.ayesha.uuid());
                assertThat(card.balanceDue()).isNull();
            });
        }

        @Test
        @DisplayName("a parent whose role lacks portal:fees sees no balance")
        void feelessDashboard() {
            PortalDashboard dashboard = world.as(world.school, world.feelessParentUser, () -> portal.dashboard());
            assertThat(dashboard.children()).singleElement()
                    .satisfies(card -> assertThat(card.balanceDue()).isNull());
        }
    }
}
