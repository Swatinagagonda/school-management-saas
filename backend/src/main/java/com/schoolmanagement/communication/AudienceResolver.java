package com.schoolmanagement.communication;

import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Turns an audience description into the user accounts it actually means.
 *
 * <p>This is the seam the whole module is built around. Producers say "tell
 * the parents"; only this class knows who that is. The event handlers, the
 * notice service and the dispatcher never ask who a parent is -- they ask this
 * class, and a rule changed here changes everywhere at once.
 *
 * <h2>Families are reached through portal eligibility, never through a role</h2>
 *
 * <p>A guardian is reached only through a {@code student_guardian} link with
 * {@code portal_access = true}, from an active account holding the system
 * {@code PARENT} role; a student only through their own active account holding
 * {@code STUDENT}. See {@link AudienceRepository} for the full rule. Holding a
 * portal role is necessary and never sufficient: nothing here selects
 * "everyone who is a parent".
 *
 * <p>That distinction is the difference between the two kinds of question
 * this class answers. A <em>notice</em> addressed to {@code PARENTS} is meant
 * for every family, so it resolves to every eligible guardian. An
 * <em>event</em> -- one child absent, one family invoiced -- is about specific
 * students, and resolves through {@link #guardiansOf} to their families only.
 * Before the portal every event addressed {@code PARENTS}; that was harmless
 * only while {@code PARENTS} meant nobody, and would have told the whole
 * school that one child was absent the moment it meant anybody.
 *
 * <h2>Empty is still said loudly</h2>
 *
 * <p>An audience that reaches nobody carries a reason, the API repeats it, and
 * a school is never left believing it told four hundred families something it
 * told nobody.
 *
 * <h2>Tenancy here is manual, and has to be</h2>
 *
 * <p>{@code User} extends {@code BaseEntity}, not {@code TenantAware}: a
 * platform operator has no school, so the column is nullable and Hibernate's
 * {@code @TenantId} cannot be applied. Every query below therefore passes
 * {@code schoolId} explicitly. This is the one part of the module where
 * forgetting the tenant would compile.
 */
@Component
public class AudienceResolver {

    private static final Logger log = LoggerFactory.getLogger(AudienceResolver.class);

    /** Role held by staff who teach. Drives the TEACHERS audience. */
    private static final String TEACHER_ROLE = "TEACHER";

    /** System portal roles (V14). Matched only where {@code school_id IS NULL}. */
    static final String PARENT_ROLE = "PARENT";
    static final String STUDENT_ROLE = "STUDENT";
    private static final List<String> PORTAL_ROLES = List.of(PARENT_ROLE, STUDENT_ROLE);

    private final AudienceRepository audiences;
    private final AcademicSessionRepository sessions;

    public AudienceResolver(AudienceRepository audiences, AcademicSessionRepository sessions) {
        this.audiences = audiences;
        this.sessions = sessions;
    }

    // =====================================================================
    // Notices: an audience the author chose
    // =====================================================================

    /**
     * The accounts a notice's audience means right now.
     *
     * @param audience        who the author had in mind
     * @param targetClassId   the class, for {@code CLASS}; otherwise ignored
     * @param targetSectionId the section, for {@code SECTION}; otherwise ignored
     * @return the recipients, and -- when there are none -- why
     */
    public Audience resolve(NoticeAudience audience, Long targetClassId, Long targetSectionId) {
        Long schoolId = TenantContext.require();

        Audience resolved = switch (audience) {
            case STAFF -> Audience.staff(audiences.findActiveStaffUserIds(),
                    "No active member of staff has an account.");
            case TEACHERS -> Audience.staff(
                    audiences.findActiveUserIdsWithRole(schoolId, TEACHER_ROLE),
                    "No active teacher has an account.");
            // D5: everyone who reached ALL before the portal, plus eligible
            // portal users -- and only eligible ones.
            case ALL -> Audience.of(
                    audiences.findActiveNonPortalUserIds(schoolId, PORTAL_ROLES),
                    union(audiences.findPortalParentUserIds(schoolId, PARENT_ROLE),
                            audiences.findPortalStudentUserIds(schoolId, STUDENT_ROLE)),
                    "No active accounts match this audience.");
            case PARENTS -> Audience.portal(
                    audiences.findPortalParentUserIds(schoolId, PARENT_ROLE),
                    "No guardian of a current student has portal access yet.");
            case STUDENTS -> Audience.portal(
                    audiences.findPortalStudentUserIds(schoolId, STUDENT_ROLE),
                    "No current student has a portal account yet.");
            case CLASS -> enrolledIn(targetClassId, "class",
                    audiences::findStudentIdsEnrolledInClass);
            case SECTION -> enrolledIn(targetSectionId, "section",
                    audiences::findStudentIdsEnrolledInSection);
        };

        log.info("Audience {} resolved to {} staff and {} portal recipient(s) for school {}",
                audience, resolved.staffUserIds().size(), resolved.portalUserIds().size(), schoolId);
        return resolved;
    }

    // =====================================================================
    // Events: particular students
    // =====================================================================

    /**
     * The school's administrators: who is told when something needs their
     * attention, such as the day's parent message limit being reached.
     */
    public Audience schoolAdmins() {
        Long schoolId = TenantContext.require();
        return Audience.staff(audiences.findActiveUserIdsWithRole(schoolId, "SCHOOL_ADMIN"),
                "The school has no active administrator.");
    }

    /**
     * Who decides on a member of staff's leave: the principals, or the school
     * admins when there is no other principal. Never the person asking, who
     * cannot decide on their own leave.
     */
    public Audience leaveDeciders(Long requesterUserId) {
        Long schoolId = TenantContext.require();
        List<Long> principals = audiences.findActiveUserIdsWithRole(schoolId, "PRINCIPAL").stream()
                .filter(id -> !id.equals(requesterUserId)).toList();
        List<Long> deciders = !principals.isEmpty() ? principals
                : audiences.findActiveUserIdsWithRole(schoolId, "SCHOOL_ADMIN").stream()
                        .filter(id -> !id.equals(requesterUserId)).toList();
        return Audience.staff(deciders, "The school has no principal or administrator who could decide.");
    }

    /** One portal account: the parent who asked for a child's leave. */
    public Audience portalUser(Long userId) {
        return Audience.portal(userId == null ? List.of() : List.of(userId), "The account no longer exists.");
    }

    /** One member of staff's own account: who asked for leave, or who approved it. */
    public Audience staffUser(Long userId) {
        return Audience.staff(userId == null ? List.of() : List.of(userId), "The account no longer exists.");
    }

    /**
     * The portal-enabled guardians of particular students, and nobody else.
     *
     * <p>What an absence or an invoice is addressed to. Guardians only: a
     * student is not told they were marked absent, and students do not see
     * fees in this version.
     */
    public Audience guardiansOf(Collection<Long> studentIds) {
        Long schoolId = TenantContext.require();
        if (studentIds.isEmpty()) {
            return Audience.portal(List.of(), "No students were named.");
        }
        return Audience.portal(
                audiences.findGuardianUserIdsOf(schoolId, studentIds, PARENT_ROLE),
                "None of their guardians has portal access.");
    }

    /**
     * Particular students' own accounts and their portal-enabled guardians.
     *
     * <p>What news about those students' work is addressed to.
     */
    public Audience familiesOf(Collection<Long> studentIds) {
        Long schoolId = TenantContext.require();
        if (studentIds.isEmpty()) {
            return Audience.portal(List.of(), "No students were named.");
        }
        return Audience.portal(
                union(audiences.findGuardianUserIdsOf(schoolId, studentIds, PARENT_ROLE),
                        audiences.findStudentUserIdsOf(schoolId, studentIds, STUDENT_ROLE)),
                "Neither these students nor their guardians have portal access.");
    }

    /** The families of every pupil in a class that sat an exam (EXM-8). */
    public Audience familiesSittingExam(Long examId) {
        TenantContext.require();
        List<Long> studentIds = audiences.findStudentIdsSittingExam(examId);
        if (studentIds.isEmpty()) {
            return Audience.portal(List.of(), "No enrolled student sat this exam.");
        }
        return familiesOf(studentIds);
    }

    // =====================================================================
    // Internals
    // =====================================================================

    /**
     * {@code CLASS} or {@code SECTION}: the families of the pupils enrolled in
     * it this session.
     */
    private Audience enrolledIn(Long targetId, String what, EnrolmentLookup lookup) {
        if (targetId == null) {
            // NoticeService refuses a CLASS or SECTION notice without a
            // target, so this is a programming error rather than a user one.
            // Said rather than thrown: the notice is already published.
            return Audience.portal(List.of(), "The notice names no " + what + ".");
        }
        Optional<AcademicSession> session = sessions.findByCurrentTrue();
        if (session.isEmpty()) {
            return Audience.portal(List.of(), "There is no current academic session.");
        }
        List<Long> studentIds = lookup.studentIds(session.get().getId(), targetId);
        if (studentIds.isEmpty()) {
            return Audience.portal(List.of(), "No student is enrolled in this " + what + ".");
        }
        return familiesOf(studentIds);
    }

    @FunctionalInterface
    private interface EnrolmentLookup {
        List<Long> studentIds(Long sessionId, Long targetId);
    }

    private static List<Long> union(List<Long> first, List<Long> second) {
        Set<Long> merged = new LinkedHashSet<>(first);
        merged.addAll(second);
        return new ArrayList<>(merged);
    }

    // =====================================================================
    // The result
    // =====================================================================

    /**
     * The outcome of resolving an audience, split by where each recipient
     * reads.
     *
     * <p>Split because the link in a notification has to be one the
     * recipient can open. Staff read the staff screens; a portal-only account
     * holds none of the staff permissions, so a staff link would be a dead end
     * for exactly the people it was sent to. The dispatcher picks each
     * recipient's link from the group they are in.
     *
     * <p>Someone in both groups -- a teacher whose child is at the school,
     * reached by {@code ALL} both as staff and as a parent -- is kept once, as
     * staff. The staff screens are open to them, and one notice is one
     * notification however many routes led to the person.
     *
     * @param staffUserIds    recipients who read the staff screens
     * @param portalUserIds   recipients who read the portal only
     * @param emptinessReason why nobody was reached, or null when somebody was
     */
    public record Audience(List<Long> staffUserIds, List<Long> portalUserIds,
                           String emptinessReason) {

        public Audience {
            staffUserIds = List.copyOf(Objects.requireNonNull(staffUserIds));
            Set<Long> staff = Set.copyOf(staffUserIds);
            portalUserIds = Objects.requireNonNull(portalUserIds).stream()
                    .filter(id -> !staff.contains(id))
                    .distinct()
                    .toList();
        }

        static Audience of(List<Long> staffUserIds, List<Long> portalUserIds, String ifEmpty) {
            boolean empty = staffUserIds.isEmpty() && portalUserIds.isEmpty();
            return new Audience(staffUserIds, portalUserIds, empty ? ifEmpty : null);
        }

        static Audience staff(List<Long> userIds, String ifEmpty) {
            return of(userIds, List.of(), ifEmpty);
        }

        static Audience portal(List<Long> userIds, String ifEmpty) {
            return of(List.of(), userIds, ifEmpty);
        }

        /** Every recipient, staff first, each once. */
        public List<Long> userIds() {
            List<Long> all = new ArrayList<>(staffUserIds);
            all.addAll(portalUserIds);
            return all;
        }

        public int size() {
            return staffUserIds.size() + portalUserIds.size();
        }

        public boolean isEmpty() {
            return size() == 0;
        }
    }
}
