package com.schoolmanagement.people.staff;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.account.RoleAllowList;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.token.TokenRevocationService;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.staff.dto.GrantableRoleResponse;
import com.schoolmanagement.people.staff.dto.StaffDetail;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Changing a staff member's sign-in role.
 *
 * <p>The rules, each checked here and tested in {@code StaffLoginRoleTest}:
 *
 * <ul>
 *   <li>only roles in {@link RoleAllowList#STAFF} -- never SUPER_ADMIN, never a
 *       portal role;</li>
 *   <li>nobody changes their own role;</li>
 *   <li>the school always keeps at least one school admin who can sign in;</li>
 *   <li>only the staff role is swapped: a teacher who is also a parent keeps
 *       the parent role, and with it their children in the portal;</li>
 *   <li>every change is written to the audit log, in the same transaction;</li>
 *   <li>the person is signed out everywhere, so they come back to the menu
 *       their new role gives. Their permissions change at once regardless:
 *       each request re-reads them.</li>
 * </ul>
 */
@Service
public class StaffLoginRoleService {

    private static final Logger log = LoggerFactory.getLogger(StaffLoginRoleService.class);

    static final String SCHOOL_ADMIN = "SCHOOL_ADMIN";

    /** The order the dropdown lists them in: most common first, the most powerful last. */
    private static final List<String> ORDER =
            List.of("TEACHER", "ACCOUNTANT", "OFFICE_CLERK", "DRIVER", "PRINCIPAL", "SCHOOL_ADMIN", "STAFF");

    @PersistenceContext
    private EntityManager entityManager;

    private final StaffRepository staffRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final StaffService staffService;
    private final TokenRevocationService tokenRevocationService;
    private final AuditLogService audit;
    private final CurrentUser currentUser;
    /** Only the principal gives or changes the Principal or Admin role (owner, 2026-12-07). */
    private final TopRoles topRoles;

    public StaffLoginRoleService(StaffRepository staffRepository,
                                 UserRepository userRepository,
                                 RoleRepository roleRepository,
                                 StaffService staffService,
                                 TokenRevocationService tokenRevocationService,
                                 AuditLogService audit,
                                 CurrentUser currentUser,
                                 TopRoles topRoles) {
        this.staffRepository = staffRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.staffService = staffService;
        this.tokenRevocationService = tokenRevocationService;
        this.audit = audit;
        this.currentUser = currentUser;
        this.topRoles = topRoles;
    }

    /** The roles a staff sign-in may be given, named and described as the database has them. */
    @Transactional(readOnly = true)
    public List<GrantableRoleResponse> grantableRoles() {
        return RoleAllowList.STAFF.roleCodes().stream()
                .filter(topRoles::mayGive)
                .sorted((a, b) -> Integer.compare(rank(a), rank(b)))
                .map(code -> roleRepository.findSystemRoleByCode(code)
                        .map(role -> new GrantableRoleResponse(role.getCode(), role.getName(), role.getDescription()))
                        .orElse(null))
                .filter(Objects::nonNull)
                .toList();
    }

    @Transactional
    public StaffDetail changeRole(UUID staffId, String roleCode) {
        if (!RoleAllowList.STAFF.permits(roleCode)) {
            throw new BusinessRuleException("That role cannot be given to a staff member");
        }
        Staff staff = staffRepository.findByUuid(staffId)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", staffId));
        if (!staff.hasLogin()) {
            throw new BusinessRuleException("%s has no sign-in account. Add one first".formatted(staff.fullName()));
        }
        Long userId = staff.getUser().getId();
        if (Objects.equals(userId, currentUser.id())) {
            throw new BusinessRuleException("You cannot change your own role. Ask another school admin");
        }
        topRoles.check(roleCode);
        // Taking the Principal or Admin role away is the principal's too.
        staff.getUser().roleCodes().forEach(topRoles::check);

        // Every school admin account in the school is locked before anything
        // is counted, in one fixed order. Two admins demoting each other at
        // the same moment are served one after the other, and the second
        // finds the first already done -- the school cannot be left with none.
        lockSchoolAdmins(TenantContext.require());

        // Read after the lock, so the roles are the ones now committed.
        User user = userRepository.findByIdWithRolesAndPermissions(userId)
                .orElseThrow(() -> ResourceNotFoundException.of("Staff member", staffId));
        entityManager.refresh(user);
        Set<String> before = staffRoles(user);
        if (before.equals(Set.of(roleCode))) {
            throw new BusinessRuleException("%s is already %s".formatted(staff.fullName(), roleName(roleCode)));
        }
        if (before.contains(SCHOOL_ADMIN) && !SCHOOL_ADMIN.equals(roleCode)
                && otherActiveAdmins(TenantContext.require(), userId) == 0) {
            throw new BusinessRuleException(
                    "%s is the only school admin who can sign in. Make someone else a school admin first"
                            .formatted(staff.fullName()));
        }

        Role role = roleRepository.findSystemRoleByCode(roleCode)
                .orElseThrow(() -> ResourceNotFoundException.of("Role", roleCode));
        before.forEach(user::removeSystemRole);
        user.addRole(role);
        userRepository.save(user);

        audit.record(AuditLogService.ROLE_CHANGED, "USER", user.getUuid().toString(),
                Map.of("roles", before, "staffId", staffId.toString()),
                Map.of("roles", List.of(roleCode), "staffId", staffId.toString()));
        tokenRevocationService.revokeAllSessionsNow(userId, "sign-in role changed to " + roleCode);
        log.info("Staff {} sign-in role changed from {} to {}", staff.getId(), before, roleCode);

        return staffService.get(staffId);
    }

    /** The staff roles this account holds; any portal role is left out, and left alone. */
    private static Set<String> staffRoles(User user) {
        Set<String> held = new TreeSet<>(user.roleCodes());
        held.retainAll(RoleAllowList.STAFF.roleCodes());
        return held;
    }

    private void lockSchoolAdmins(Long schoolId) {
        entityManager.createNativeQuery("""
                        SELECT u.id FROM users u
                          JOIN user_roles ur ON ur.user_id = u.id
                          JOIN roles r ON r.id = ur.role_id
                         WHERE u.school_id = :school AND r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN'
                         ORDER BY u.id
                           FOR UPDATE OF u
                        """)
                .setParameter("school", schoolId)
                .getResultList();
    }

    /**
     * School admins other than this one who can sign in. A temporary lock
     * after wrong passwords still counts: it clears by itself. Suspended and
     * never-activated accounts do not.
     */
    private long otherActiveAdmins(Long schoolId, Long exceptUserId) {
        Number count = (Number) entityManager.createNativeQuery("""
                        SELECT COUNT(DISTINCT u.id) FROM users u
                          JOIN user_roles ur ON ur.user_id = u.id
                          JOIN roles r ON r.id = ur.role_id
                         WHERE u.school_id = :school AND r.school_id IS NULL AND r.code = 'SCHOOL_ADMIN'
                           AND u.id <> :except AND u.status IN ('ACTIVE', 'LOCKED')
                        """)
                .setParameter("school", schoolId)
                .setParameter("except", exceptUserId)
                .getSingleResult();
        return count.longValue();
    }

    private String roleName(String code) {
        return roleRepository.findSystemRoleByCode(code).map(Role::getName).orElse(code);
    }

    private static int rank(String code) {
        int i = ORDER.indexOf(code);
        return i < 0 ? ORDER.size() : i;
    }
}
