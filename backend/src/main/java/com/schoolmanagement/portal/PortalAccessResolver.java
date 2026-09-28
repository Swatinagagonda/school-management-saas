package com.schoolmanagement.portal;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.people.guardian.StudentGuardian;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Who a portal request is about. The single choke point of the portal.
 *
 * <p>The existing attendance, result, fee and timetable services accept any
 * student in the school -- they were written for staff, who may see every
 * student. So nothing in the portal passes a student to them except a
 * {@link Student} this class returned, and this class returns only:
 *
 * <ul>
 *   <li><strong>for a parent</strong>, a child linked to the guardian whose
 *       login made the request, with {@code portal_access} switched on for
 *       that link, neither side archived. The child id in the URL is a
 *       question, never an answer: it is looked up <em>through</em> the
 *       caller's own links, in one query;</li>
 *   <li><strong>for a student</strong>, the student whose login made the
 *       request, while they are {@code ACTIVE} and not archived. There is no
 *       id to supply.</li>
 * </ul>
 *
 * <h2>One answer for every refusal</h2>
 *
 * <p>A child who is not yours, another family's, another school's, archived,
 * switched off, or who does not exist at all produces the same
 * {@link ResourceNotFoundException} with the same message. A 403 for "exists
 * but not yours" would let anyone enumerate the school's students one
 * guessed UUID at a time.
 *
 * <h2>Nothing is cached</h2>
 *
 * <p>Links and access are read on every request and never placed in the
 * token, so switching access off, unlinking a child or archiving one takes
 * effect on the very next request.
 *
 * <p>The permission is checked here as well as on the controllers. The
 * controller check decides the status code a wrong kind of caller sees; this
 * one means the resolver stays safe if a future endpoint forgets.
 */
@Component
@Transactional(readOnly = true)
public class PortalAccessResolver {

    static final String PARENT_PERMISSION = "portal:parent";
    static final String STUDENT_PERMISSION = "portal:student";

    private final StudentGuardianRepository links;
    private final StudentRepository students;
    private final CurrentUser currentUser;

    public PortalAccessResolver(StudentGuardianRepository links,
                                StudentRepository students,
                                CurrentUser currentUser) {
        this.links = links;
        this.students = students;
        this.currentUser = currentUser;
    }

    /** The children the calling parent may see, alphabetically. Empty for anyone else. */
    public List<StudentGuardian> children() {
        return caller(PARENT_PERMISSION)
                .map(principal -> links.findPortalChildren(principal.getId()))
                .orElse(List.of());
    }

    /**
     * One child the calling parent may see, with the link it was reached
     * through.
     *
     * @throws ResourceNotFoundException for every reason the child is not
     *                                   visible, indistinguishably
     */
    public StudentGuardian child(UUID childId) {
        return caller(PARENT_PERMISSION)
                .flatMap(principal -> links.findPortalChild(principal.getId(), childId))
                .orElseThrow(() -> ResourceNotFoundException.of("Child", childId));
    }

    /**
     * The calling student themselves.
     *
     * @throws ResourceNotFoundException if the caller is not a current student
     */
    public Student self() {
        return caller(STUDENT_PERMISSION)
                .flatMap(principal -> students.findLiveByUserId(principal.getId()))
                .filter(student -> student.getStatus() == StudentStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found"));
    }

    /**
     * The caller, if they hold the permission and belong to the request's
     * school. The school check is belt and braces: the loader already refuses
     * a token whose school does not match its user.
     */
    private java.util.Optional<UserPrincipal> caller(String permission) {
        return currentUser.principal()
                .filter(principal -> principal.hasPermission(permission))
                .filter(principal -> TenantContext.isSet()
                        && Objects.equals(principal.getSchoolId(), TenantContext.getOrNoTenant()));
    }
}
