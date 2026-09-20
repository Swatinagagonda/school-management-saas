package com.schoolmanagement.dashboard;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.dashboard.dto.DashboardResponse;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.platform.campus.CampusRepository;
import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.SchoolStatus;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.platform.session.dto.AcademicSessionResponse;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Builds the administrator dashboard.
 *
 * <p><strong>Requirement DSH-1: every figure is computed from the database for
 * the caller's own school.</strong> There is no seeded, placeholder or
 * hardcoded number anywhere in this class, and the counts are {@code COUNT}
 * queries rather than {@code findAll().size()} -- the difference at a
 * two-thousand-student school is one integer versus every row.
 *
 * <p>Where a module does not exist yet, the dashboard says so rather than
 * reporting a zero. "0 students" is indistinguishable from real data and would
 * be a lie by omission; an upcoming task is honest.
 */
@Service
public class DashboardService {

    private final SchoolRepository schoolRepository;
    private final CampusRepository campusRepository;
    private final AcademicSessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final StaffRepository staffRepository;

    public DashboardService(SchoolRepository schoolRepository,
                            CampusRepository campusRepository,
                            AcademicSessionRepository sessionRepository,
                            UserRepository userRepository,
                            StudentRepository studentRepository,
                            StaffRepository staffRepository) {
        this.schoolRepository = schoolRepository;
        this.campusRepository = campusRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.staffRepository = staffRepository;
    }

    @Transactional(readOnly = true)
    public DashboardResponse forCurrentSchool() {
        Long schoolId = TenantContext.require();

        School school = schoolRepository.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
        Plan plan = school.getPlan();

        // Tenant-filtered by Hibernate and by a PostgreSQL policy, so these
        // counts cannot include another school's rows.
        long campuses = campusRepository.count();
        long sessions = sessionRepository.count();
        long activeUsers = userRepository.countActiveBySchoolId(schoolId);
        long activeStudents =
                studentRepository.countByStatusAndDeletedAtIsNull(StudentStatus.ACTIVE);
        long activeStaff = staffRepository.countByStatusAndDeletedAtIsNull(StaffStatus.ACTIVE);
        long teachers = staffRepository.countByStaffTypeAndStatusAndDeletedAtIsNull(
                StaffType.TEACHING, StaffStatus.ACTIVE);

        AcademicSession current = sessionRepository.findByCurrentTrue().orElse(null);
        boolean profileComplete = isProfileComplete(school);

        return new DashboardResponse(
                new DashboardResponse.SchoolSummary(
                        school.getName(), school.getCode(), school.getStatus(),
                        school.getCurrency(), school.getTimezone(), profileComplete),

                new DashboardResponse.SubscriptionSummary(
                        plan.getCode(), plan.getName(),
                        plan.getMaxStudents(), plan.getMaxCampuses(),
                        school.getTrialEndsAt(),
                        daysRemainingInTrial(school)),

                new DashboardResponse.UsageSummary(
                        campuses, plan.getMaxCampuses(), activeUsers, sessions,
                        activeStudents, plan.getMaxStudents(), activeStaff, teachers),

                current == null ? null : AcademicSessionResponse.from(current),

                setupTasks(profileComplete, campuses, sessions, activeUsers,
                        activeStudents, activeStaff, current));
    }

    /**
     * Whole days left in the trial, or null if the school is not on trial.
     *
     * <p>Never negative: an expired trial reads as 0 rather than as a negative
     * count, which would render as "-3 days remaining".
     */
    private Long daysRemainingInTrial(School school) {
        if (school.getStatus() != SchoolStatus.TRIAL || school.getTrialEndsAt() == null) {
            return null;
        }
        long days = Duration.between(Instant.now(), school.getTrialEndsAt()).toDays();
        return Math.max(days, 0);
    }

    /** A profile is complete when a parent could actually contact the school. */
    private boolean isProfileComplete(School school) {
        return notBlank(school.getEmail())
                && notBlank(school.getPhone())
                && notBlank(school.getAddress());
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    /**
     * The onboarding checklist.
     *
     * <p>Every {@code done} flag is derived from data that was just queried.
     * Tasks whose module is not built yet are marked unavailable, so the UI can
     * present them as upcoming rather than as something the user has failed to
     * do.
     */
    private List<DashboardResponse.SetupTask> setupTasks(boolean profileComplete,
                                                         long campuses,
                                                         long sessions,
                                                         long activeUsers,
                                                         long activeStudents,
                                                         long activeStaff,
                                                         AcademicSession current) {
        return List.of(
                new DashboardResponse.SetupTask(
                        "SCHOOL_PROFILE", "Complete your school profile",
                        "Add contact details so they appear on receipts and notices.",
                        profileComplete, true, "/settings/school"),

                new DashboardResponse.SetupTask(
                        "CAMPUS", "Set up your campuses",
                        "Every student and staff member belongs to a campus.",
                        campuses > 0, true, "/settings/campuses"),

                new DashboardResponse.SetupTask(
                        "SESSION", "Choose your academic session",
                        "Attendance, fees and exams are all recorded against a session.",
                        current != null && sessions > 0, true, "/settings/sessions"),

                // Now a real, completable task: the staff module exists.
                new DashboardResponse.SetupTask(
                        "TEAM", "Add your teachers and staff",
                        "Record your employees and give them their own sign-in.",
                        activeStaff > 0, true, "/staff"),

                new DashboardResponse.SetupTask(
                        "CLASSES", "Create classes and sections",
                        "Arriving with the academics module.",
                        false, false, "/academics/classes"),

                // Now a real, completable task: the students module exists.
                new DashboardResponse.SetupTask(
                        "STUDENTS", "Admit your students",
                        "Add your students so attendance and fees have someone to record against.",
                        activeStudents > 0, true, "/students"));
    }
}
