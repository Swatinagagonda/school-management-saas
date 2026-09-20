package com.schoolmanagement.exams;

import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.academics.subject.Subject;
import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.people.assignment.TeacherAssignmentRepository;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Who may enter marks for a given paper.
 *
 * <p>A second authorisation layer on top of {@code @PreAuthorize}, for the
 * same reason attendance needed one: every teacher holds {@code marks:enter},
 * so the annotation alone would let any of them mark any paper.
 *
 * <p><strong>This rule is stricter than the attendance one.</strong>
 * Attendance lets the class teacher mark the whole register, because the form
 * tutor owns the morning roll call. Marks are subject expertise: the class
 * teacher of Grade 5 A has no business entering its Physics results unless
 * they teach Physics to that section. So the check is against the exact
 * (staff, section, subject, session) assignment, not merely the section.
 */
@Component
public class MarksAuthorizer {

    /**
     * Administrators are identified by a permission rather than a role name.
     * Roles are data -- a school can create its own -- so keying on
     * ROLE_SCHOOL_ADMIN would exclude a custom "Head of Examinations" role
     * that was granted the same authority deliberately.
     */
    private static final String ADMIN_PERMISSION = "exam:manage";

    private final TeacherAssignmentRepository assignmentRepository;
    private final StaffRepository staffRepository;
    private final CurrentUser currentUser;

    public MarksAuthorizer(TeacherAssignmentRepository assignmentRepository,
                           StaffRepository staffRepository,
                           CurrentUser currentUser) {
        this.assignmentRepository = assignmentRepository;
        this.staffRepository = staffRepository;
        this.currentUser = currentUser;
    }

    /** Throws 403 unless the caller may enter marks for this subject and section. */
    public void requireCanEnterMarks(Section section, Subject subject, AcademicSession session) {
        if (!canEnterMarks(section, subject, session)) {
            // Deliberately vague. Confirming "you are not the assigned
            // teacher" would tell a prober that the paper exists and who owns
            // it.
            throw new MarksAccessDeniedException(
                    "You are not assigned to teach this subject in this section.");
        }
    }

    public boolean canEnterMarks(Section section, Subject subject, AcademicSession session) {
        Optional<UserPrincipal> caller = currentUser.principal();
        if (caller.isEmpty()) {
            return false;
        }
        if (caller.get().getPermissions().contains(ADMIN_PERMISSION)) {
            return true;
        }

        Optional<Staff> staff = staffRepository.findByUserId(caller.get().getId());
        if (staff.isEmpty()) {
            // A login with marks:enter but no staff record: nothing ties them
            // to a subject, so there is no paper they own.
            return false;
        }

        return assignmentRepository.teachesSubjectInSection(
                staff.get().getId(), section.getId(), subject.getId(), session.getId());
    }

    /** 403, raised from the service layer rather than by {@code @PreAuthorize}. */
    public static class MarksAccessDeniedException extends ApiException {
        public MarksAccessDeniedException(String message) {
            super(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED, message);
        }
    }
}
