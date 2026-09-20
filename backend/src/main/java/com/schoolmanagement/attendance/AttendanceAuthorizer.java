package com.schoolmanagement.attendance;

import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.people.assignment.TeacherAssignmentRepository;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * ATT-9: only the assigned teacher, or an administrator, may mark a section.
 *
 * <p>A second authorisation layer on top of {@code @PreAuthorize}. The
 * annotation answers "may this person mark attendance at all?"; this answers
 * "may they mark <em>this</em> section?", which no static permission can
 * express. Without it, any teacher in the school could mark any register --
 * every teacher holds {@code attendance:mark}.
 *
 * <p>This is exactly the check {@code teacher_assignments} was built to
 * support in Phase 8.
 */
@Component
public class AttendanceAuthorizer {

    /**
     * Administrators are identified by {@code academics:manage} rather than by
     * a role name. Roles are data -- a school can create its own -- so keying
     * on ROLE_SCHOOL_ADMIN would silently exclude a custom "Head Teacher" role
     * that was granted the same authority on purpose.
     */
    private static final String ADMIN_PERMISSION = "academics:manage";

    private final TeacherAssignmentRepository assignmentRepository;
    private final StaffRepository staffRepository;

    public AttendanceAuthorizer(TeacherAssignmentRepository assignmentRepository,
                                StaffRepository staffRepository) {
        this.assignmentRepository = assignmentRepository;
        this.staffRepository = staffRepository;
    }

    /** Throws 403 unless the caller may mark this section. */
    public void requireCanMark(Section section, AcademicSession session) {
        if (!canMark(section, session)) {
            // Deliberately vague about why. Confirming "you are not the
            // assigned teacher" would tell a prober that the section exists
            // and that someone else owns it.
            throw new AttendanceAccessDeniedException(
                    "You are not assigned to this section and cannot mark its attendance.");
        }
    }

    public boolean canMark(Section section, AcademicSession session) {
        Optional<UserPrincipal> caller = currentPrincipal();
        if (caller.isEmpty()) {
            return false;
        }
        UserPrincipal principal = caller.get();

        if (principal.getPermissions().contains(ADMIN_PERMISSION)) {
            return true;
        }

        Optional<Staff> staff = staffRepository.findByUserId(principal.getId());
        if (staff.isEmpty()) {
            // A login with attendance:mark but no staff record -- nothing ties
            // them to a section, so there is no section they own.
            return false;
        }
        Staff member = staff.get();

        // The class teacher owns the daily register even for periods they do
        // not personally take. That is how schools actually work: the form
        // tutor marks the morning register.
        if (section.getClassTeacher() != null
                && section.getClassTeacher().getId().equals(member.getId())) {
            return true;
        }

        return assignmentRepository.teachesSection(member.getId(), section.getId(), session.getId());
    }

    /** The authenticated user's id, for stamping {@code marked_by}. */
    public Long currentUserId() {
        return currentPrincipal().map(UserPrincipal::getId).orElse(null);
    }

    public boolean hasAdminOverride() {
        return currentPrincipal()
                .map(principal -> principal.getPermissions().contains(ADMIN_PERMISSION))
                .orElse(false);
    }

    private Optional<UserPrincipal> currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof UserPrincipal principal)) {
            return Optional.empty();
        }
        return Optional.of(principal);
    }

    /** 403, raised from the service layer rather than by {@code @PreAuthorize}. */
    public static class AttendanceAccessDeniedException extends ApiException {
        public AttendanceAccessDeniedException(String message) {
            super(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED, message);
        }
    }
}
