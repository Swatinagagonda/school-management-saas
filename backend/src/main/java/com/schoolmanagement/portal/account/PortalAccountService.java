package com.schoolmanagement.portal.account;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.DuplicateResourceException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.account.AccountProvisioner;
import com.schoolmanagement.iam.password.PasswordResetService;
import com.schoolmanagement.iam.account.RoleAllowList;
import com.schoolmanagement.iam.token.RefreshTokenRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.iam.user.UserStatus;
import com.schoolmanagement.messaging.MobileNumber;
import com.schoolmanagement.people.guardian.Guardian;
import com.schoolmanagement.people.guardian.GuardianRepository;
import com.schoolmanagement.people.guardian.StudentGuardian;
import com.schoolmanagement.people.guardian.StudentGuardianRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.people.student.StudentStatus;
import com.schoolmanagement.platform.plan.PlanFeature;
import com.schoolmanagement.platform.plan.PlanGuard;
import com.schoolmanagement.portal.account.dto.CreateParentAccountRequest;
import com.schoolmanagement.portal.account.dto.CreateStudentAccountRequest;
import com.schoolmanagement.portal.account.dto.PortalAccountView;
import com.schoolmanagement.portal.account.dto.PortalAccountsResponse;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Issuing, sharing, and withdrawing portal logins, and deciding which child
 * each guardian may see.
 *
 * <h2>What the request can and cannot say</h2>
 *
 * <p>A request names a guardian or a student by UUID, and those are looked up
 * through tenant-filtered repositories under row-level security -- another
 * school's guardian is simply not found. It never names a role (the endpoint
 * decides: guardians get {@code PARENT}, students {@code STUDENT}) and never
 * names an account by id: an existing account is found by email within the
 * caller's own school, and every other action reaches the account through the
 * guardian or student it belongs to. So there is no way to aim these
 * endpoints at an administrator's login, or at anyone in another school.
 *
 * <h2>Nothing here grants access to a child</h2>
 *
 * <p>Creating a parent login switches on no {@code portal_access}. A login
 * with no enabled link sees nothing and is told nothing; each child is a
 * separate, deliberate decision through {@link #setPortalAccess}.
 *
 * <h2>Revoking keeps the history</h2>
 *
 * <p>The user row and its guardian or student link are never deleted, so
 * whatever the account did is still attributable. A portal-only login is
 * suspended; a teacher's shared login (D2) loses only its {@code PARENT} role
 * and goes on working for their job. Either way every refresh token is
 * revoked, and the account is refused on its next request -- permissions and
 * status are loaded from the database each time, so there is no token
 * lifetime to wait out.
 */
@Service
@Transactional
public class PortalAccountService {

    private static final Logger log = LoggerFactory.getLogger(PortalAccountService.class);

    static final String PARENT_ROLE = "PARENT";
    static final String STUDENT_ROLE = "STUDENT";

    private final GuardianRepository guardianRepository;
    private final StudentRepository studentRepository;
    private final StudentGuardianRepository linkRepository;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccountProvisioner accountProvisioner;
    private final CurrentUser currentUser;
    private final PasswordResetService passwordResetService;
    private final PlanGuard planGuard;

    public PortalAccountService(GuardianRepository guardianRepository,
                                StudentRepository studentRepository,
                                StudentGuardianRepository linkRepository,
                                UserRepository userRepository,
                                RefreshTokenRepository refreshTokenRepository,
                                AccountProvisioner accountProvisioner,
                                CurrentUser currentUser,
                                PasswordResetService passwordResetService,
                                PlanGuard planGuard) {
        this.passwordResetService = passwordResetService;
        this.planGuard = planGuard;
        this.guardianRepository = guardianRepository;
        this.studentRepository = studentRepository;
        this.linkRepository = linkRepository;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.accountProvisioner = accountProvisioner;
        this.currentUser = currentUser;
    }

    // =====================================================================
    // Read
    // =====================================================================

    @Transactional(readOnly = true)
    public PortalAccountsResponse forStudent(UUID studentId) {
        return toResponse(findStudent(studentId));
    }

    // =====================================================================
    // Issue
    // =====================================================================

    /**
     * Gives a guardian a portal login: a new one, or their existing staff
     * login (D2).
     */
    public PortalAccountView createParentAccount(UUID guardianId, CreateParentAccountRequest request) {
        planGuard.requireFeature(PlanFeature.PARENT_PORTAL);
        Guardian guardian = findGuardian(guardianId);
        if (guardian.getUser() != null) {
            throw new DuplicateResourceException("This guardian already has a portal account");
        }

        User account;
        if (request.signsInByPhone()) {
            requireMobile(guardian.getPhone(), guardian.getFirstName() + " " + guardian.getLastName());
            account = accountProvisioner.createPhoneAccount(RoleAllowList.PORTAL, PARENT_ROLE,
                    guardian.getFirstName(), guardian.getLastName());
        } else if (request.sharesExistingAccount()) {
            account = shareStaffAccount(request.email());
        } else {
            account = accountProvisioner.createAccount(RoleAllowList.PORTAL, PARENT_ROLE,
                    request.email(), request.initialPassword(),
                    guardian.getFirstName(), guardian.getLastName());
        }

        guardian.linkAccount(account);
        guardianRepository.saveAndFlush(guardian);

        log.info("Portal: user {} gave guardian {} the {} login {}", currentUser.id(), guardian.getId(),
                request.signsInByPhone() ? "phone-only" : request.sharesExistingAccount() ? "shared staff" : "new",
                account.getId());
        return toView(account, PARENT_ROLE, guardian.getPhone());
    }

    /** Gives a current student their own portal login (D3: email required). */
    public PortalAccountView createStudentAccount(UUID studentId, CreateStudentAccountRequest request) {
        planGuard.requireFeature(PlanFeature.PARENT_PORTAL);
        Student student = findStudent(studentId);
        if (student.getUser() != null) {
            throw new DuplicateResourceException("This student already has a portal account");
        }
        requireCurrent(student);

        User account;
        if (request.signsInByPhone()) {
            requireMobile(student.getPhone(), student.getFirstName() + " " + student.getLastName());
            account = accountProvisioner.createPhoneAccount(RoleAllowList.PORTAL, STUDENT_ROLE,
                    student.getFirstName(), student.getLastName());
        } else {
            account = accountProvisioner.createAccount(RoleAllowList.PORTAL, STUDENT_ROLE,
                    request.email(), request.initialPassword(),
                    student.getFirstName(), student.getLastName());
        }

        student.linkAccount(account);
        studentRepository.saveAndFlush(student);

        log.info("Portal: user {} gave student {} login {}", currentUser.id(), student.getId(), account.getId());
        return toView(account, STUDENT_ROLE, student.getPhone());
    }

    // =====================================================================
    // Per-child access
    // =====================================================================

    /**
     * Whether one guardian may see one child.
     *
     * <p>Read on every portal request and every notification, never cached
     * and never put in a token, so it takes effect on the next request.
     */
    public PortalAccountsResponse setPortalAccess(UUID studentId, UUID guardianId, boolean portalAccess) {
        if (portalAccess) {
            planGuard.requireFeature(PlanFeature.PARENT_PORTAL);
        }
        Student student = findStudent(studentId);
        Guardian guardian = findGuardian(guardianId);

        StudentGuardian link = linkRepository.findByStudentIdAndGuardianId(student.getId(), guardian.getId())
                .orElseThrow(() -> new ResourceNotFoundException("That guardian is not linked to this student"));

        link.setPortalAccess(portalAccess);
        linkRepository.saveAndFlush(link);

        log.info("Portal: user {} turned portal access {} for guardian {} to student {}",
                currentUser.id(), portalAccess ? "ON" : "OFF", guardian.getId(), student.getId());
        return toResponse(student);
    }

    // =====================================================================
    // Revoke and reinstate
    // =====================================================================

    public PortalAccountView revokeGuardian(UUID guardianId) {
        Guardian guardian = findGuardian(guardianId);
        return revoke(accountOf(guardian.getUser(), "guardian"), PARENT_ROLE);
    }

    public PortalAccountView revokeStudent(UUID studentId) {
        Student student = findStudent(studentId);
        return revoke(accountOf(student.getUser(), "student"), STUDENT_ROLE);
    }

    public PortalAccountView reinstateGuardian(UUID guardianId) {
        planGuard.requireFeature(PlanFeature.PARENT_PORTAL);
        Guardian guardian = findGuardian(guardianId);
        return reinstate(accountOf(guardian.getUser(), "guardian"), PARENT_ROLE);
    }

    /** Only while the student is at the school: the login would not work otherwise. */
    public PortalAccountView reinstateStudent(UUID studentId) {
        planGuard.requireFeature(PlanFeature.PARENT_PORTAL);
        Student student = findStudent(studentId);
        User account = accountOf(student.getUser(), "student");
        requireCurrent(student);
        return reinstate(account, STUDENT_ROLE);
    }

    // =====================================================================
    // Password reset by the school office
    // =====================================================================

    /**
     * A temporary password for a guardian's login, to be replaced at their
     * next sign-in. A shared staff login is the same account, so this is its
     * staff password too -- which is why it needs portal:manage, an
     * administrator's permission. Status is untouched: a revoked login stays
     * revoked.
     */
    public void resetGuardianPassword(UUID guardianId, String temporaryPassword) {
        Guardian guardian = findGuardian(guardianId);
        passwordResetService.setTemporaryPassword(withPassword(accountOf(guardian.getUser(), "guardian")), temporaryPassword);
    }

    public void resetStudentPassword(UUID studentId, String temporaryPassword) {
        Student student = findStudent(studentId);
        passwordResetService.setTemporaryPassword(withPassword(accountOf(student.getUser(), "student")), temporaryPassword);
    }

    /** A phone-only login has no password to reset: its owner asks for a new code. */
    private static User withPassword(User account) {
        if (account.signsInByPhoneOnly()) {
            throw new BusinessRuleException("This login signs in with a code sent to their phone. There is no password to reset.");
        }
        return account;
    }

    /** Phone sign-in sends a code to this number, so it must be a mobile that can take one. */
    private static void requireMobile(String phone, String name) {
        if (MobileNumber.toE164(phone).isEmpty()) {
            throw new BusinessRuleException("Add a 10-digit mobile number for " + name
                    + " first: phone sign-in sends a code to it.");
        }
    }

    private PortalAccountView revoke(User account, String portalRole) {
        if (holdsOtherRoles(account, portalRole)) {
            // Their job is not the portal's to end: take away only what the
            // portal gave.
            account.removeSystemRole(portalRole);
        } else if (account.getStatus() != UserStatus.SUSPENDED) {
            account.setStatus(UserStatus.SUSPENDED);
        }
        userRepository.saveAndFlush(account);

        int sessions = refreshTokenRepository.revokeAllForUser(account.getId(), Instant.now());
        log.info("Portal: user {} revoked {} access for login {}; {} session(s) revoked",
                currentUser.id(), portalRole, account.getId(), sessions);
        return toView(account, portalRole);
    }

    private PortalAccountView reinstate(User account, String portalRole) {
        if (holdsOtherRoles(account, portalRole)) {
            // A shared login's status belongs to its staff side -- someone who
            // has left the school stays suspended; only the role comes back.
            if (!account.holdsSystemRole(portalRole)) {
                accountProvisioner.grantRole(RoleAllowList.PORTAL, account, portalRole);
            }
        } else if (account.getStatus() == UserStatus.SUSPENDED) {
            account.setStatus(UserStatus.ACTIVE);
            userRepository.saveAndFlush(account);
        }

        log.info("Portal: user {} reinstated {} access for login {}", currentUser.id(), portalRole, account.getId());
        return toView(account, portalRole);
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    /**
     * The existing staff login a guardian will share (D2).
     *
     * <p>Found by email within the caller's school only. It must be an active
     * staff login that is nobody's portal login yet: a student's login can
     * never become a parent's, and one account is one guardian.
     */
    private User shareStaffAccount(String email) {
        Long schoolId = TenantContext.require();
        User account = userRepository.findByEmailAndSchoolId(email, schoolId)
                .orElseThrow(() -> new BusinessRuleException("No account with that email exists in this school"));

        if (account.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException("That account is not active");
        }
        if (account.holdsSystemRole(STUDENT_ROLE) || studentRepository.existsByUserId(account.getId())) {
            throw new BusinessRuleException("A student's login cannot be a guardian's");
        }
        if (guardianRepository.existsByUserId(account.getId())) {
            throw new DuplicateResourceException("That account is already another guardian's portal login");
        }
        boolean isStaff = RoleAllowList.STAFF.roleCodes().stream().anyMatch(account::holdsSystemRole);
        if (!isStaff) {
            throw new BusinessRuleException("Only a member of staff's login can be shared with a guardian");
        }
        return accountProvisioner.grantRole(RoleAllowList.PORTAL, account, PARENT_ROLE);
    }

    private Guardian findGuardian(UUID id) {
        return guardianRepository.findByUuid(id)
                .filter(guardian -> !guardian.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Guardian", id));
    }

    private Student findStudent(UUID id) {
        return studentRepository.findByUuid(id)
                .filter(student -> !student.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", id));
    }

    private static void requireCurrent(Student student) {
        if (student.getStatus() != StudentStatus.ACTIVE) {
            throw new BusinessRuleException("Only a current student can use the portal");
        }
    }

    /**
     * The login linked from a guardian or student row, checked against the
     * caller's school.
     *
     * <p>{@code users} is not tenant-aware, so this is the check that would
     * catch a link pointing across schools, however it got there.
     */
    private User accountOf(User account, String whose) {
        if (account == null || !Objects.equals(account.getSchoolId(), TenantContext.require())) {
            throw new ResourceNotFoundException("This " + whose + " has no portal account");
        }
        return account;
    }

    /** Whether the account holds any role besides this portal role -- a staff side. */
    private static boolean holdsOtherRoles(User account, String portalRole) {
        return account.getRoles().stream()
                .anyMatch(role -> !(role.getSchoolId() == null && role.getCode().equals(portalRole)));
    }

    private PortalAccountsResponse toResponse(Student student) {
        List<PortalAccountsResponse.GuardianAccess> guardians = linkRepository.findByStudentId(student.getId())
                .stream()
                .filter(link -> !link.getGuardian().isDeleted())
                .map(link -> new PortalAccountsResponse.GuardianAccess(
                        link.getGuardian().getUuid(),
                        link.getGuardian().fullName(),
                        link.getRelationship(),
                        link.isPortalAccess(),
                        link.getGuardian().getUser() == null
                                ? null : toView(link.getGuardian().getUser(), PARENT_ROLE)))
                .toList();

        return new PortalAccountsResponse(student.getUuid(), student.fullName(), student.getStatus(),
                student.getUser() == null ? null : toView(student.getUser(), STUDENT_ROLE), guardians);
    }

    private static PortalAccountView toView(User account, String portalRole) {
        return toView(account, portalRole, account.getSignInPhone());
    }

    /**
     * @param phone the number a phone-only login signs in with. Passed in when
     *              the login was made a moment ago: the database copies it onto
     *              the account, but this copy of the account was loaded before.
     */
    private static PortalAccountView toView(User account, String portalRole, String phone) {
        return new PortalAccountView(
                account.getEmail(),
                account.signsInByPhoneOnly() && phone != null
                        ? MobileNumber.mask(MobileNumber.toE164(phone).orElse(phone)) : null,
                account.getStatus() == UserStatus.ACTIVE && account.holdsSystemRole(portalRole),
                account.isMustChangePassword(),
                holdsOtherRoles(account, portalRole),
                account.getLastLoginAt());
    }
}
