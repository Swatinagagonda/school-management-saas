package com.schoolmanagement.iam.access;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.iam.access.AdminFeature.FeesLevel;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Admin access (owner, 2026-11-30): the principal chooses which features each school admin may use.
 *
 * <p>{@link #effectivePermissions} is the one place that applies the choices. A person's permissions are read on
 * every request and again when they sign in, so a switch turned off is refused by every endpoint straight away,
 * and the menu (built from the same permissions) hides it. Only the system School admin role is limited; any
 * other role a person holds counts in full.
 */
@Service
public class AdminAccessService {

    public static final String SCHOOL_ADMIN = "SCHOOL_ADMIN";
    public static final String ACCESS_CHANGED = "ADMIN_ACCESS_CHANGED";

    /** One admin account and what is switched on for it. */
    public record AdminView(UUID id, String name, String email, boolean active, List<String> features,
                            String feesLevel, boolean everything) {
    }

    private final AdminAccessRepository repository;
    private final AdminAccessReader reader;
    private final UserRepository users;
    private final AuditLogService audit;

    public AdminAccessService(AdminAccessRepository repository, AdminAccessReader reader, UserRepository users,
                              AuditLogService audit) {
        this.repository = repository;
        this.reader = reader;
        this.users = users;
        this.audit = audit;
    }

    // =====================================================================
    // Applying the choices: every request, and sign-in
    // =====================================================================

    /** The permissions this person really has: all of them, but a school admin's are cut to what is switched on. */
    public Set<String> effectivePermissions(User user) {
        Role adminRole = user.getRoles().stream()
                .filter(r -> r.getSchoolId() == null && SCHOOL_ADMIN.equals(r.getCode()))
                .findFirst().orElse(null);
        if (adminRole == null || user.getSchoolId() == null) {
            return user.permissionCodes();
        }
        Optional<AdminAccess> access = TenantContext.get().filter(t -> t.equals(user.getSchoolId())).isPresent()
                // This request's transaction began with the school in view.
                ? repository.findByUserId(user.getId())
                // Sign-in: no school in view yet; read it in a transaction that has it.
                : TenantContext.runAs(user.getSchoolId(), () -> reader.read(user.getId()));
        Set<AdminFeature> on = access.map(AdminAccess::on).orElseGet(() -> EnumSet.noneOf(AdminFeature.class));
        FeesLevel fees = access.map(AdminAccess::getFeesLevel).orElse(FeesLevel.NONE);

        Set<String> permissions = new LinkedHashSet<>();
        for (Role role : user.getRoles()) {
            if (role != adminRole) {
                permissions.addAll(role.permissionCodes());
            }
        }
        permissions.addAll(AdminFeature.effective(adminRole.permissionCodes(), on, fees));
        return permissions;
    }

    // =====================================================================
    // The principal's page
    // =====================================================================

    @Transactional(readOnly = true)
    public List<AdminView> list() {
        List<User> admins = users.findSchoolAdmins(TenantContext.require());
        Map<Long, AdminAccess> rows = new LinkedHashMap<>();
        repository.findByUserIdIn(admins.stream().map(User::getId).toList()).forEach(a -> rows.put(a.getUserId(), a));
        List<AdminView> views = new ArrayList<>();
        for (User admin : admins) {
            views.add(view(admin, rows.get(admin.getId())));
        }
        return views;
    }

    /** Switches one admin's features: the Fees level, and which others are on. Recorded with who did it. */
    @Transactional
    public AdminView change(UUID adminId, Set<AdminFeature> on, FeesLevel fees) {
        User admin = users.findByUuid(adminId)
                .filter(u -> TenantContext.require().equals(u.getSchoolId()))
                .filter(u -> u.getRoles().stream().anyMatch(r -> r.getSchoolId() == null && SCHOOL_ADMIN.equals(r.getCode())))
                .orElseThrow(() -> ResourceNotFoundException.of("Admin", adminId));
        AdminAccess row = repository.findByUserId(admin.getId()).orElse(null);
        Map<String, Object> before = describe(row);
        if (row == null) {
            row = new AdminAccess(admin.getId(), on, fees);
        } else {
            row.change(on, fees);
        }
        repository.save(row);
        audit.record(ACCESS_CHANGED, "USER", admin.getUuid().toString(), before, describe(row));
        return view(admin, row);
    }

    /** The first admin of a new school keeps everything: nobody else could switch anything on yet. */
    @Transactional
    public void grantEverything(Long adminUserId) {
        AdminAccess row = repository.findByUserId(adminUserId).orElse(null);
        Set<AdminFeature> all = EnumSet.allOf(AdminFeature.class);
        if (row == null) {
            repository.save(new AdminAccess(adminUserId, all, FeesLevel.SETUP));
        } else {
            row.change(all, FeesLevel.SETUP);
        }
    }

    // =====================================================================

    private static AdminView view(User admin, AdminAccess row) {
        Set<AdminFeature> on = row == null ? EnumSet.noneOf(AdminFeature.class) : row.on();
        FeesLevel fees = row == null ? FeesLevel.NONE : row.getFeesLevel();
        return new AdminView(admin.getUuid(), admin.fullName(), admin.getEmail(),
                admin.getStatus().permitsLogin(), on.stream().map(Enum::name).sorted().toList(), fees.name(),
                on.size() == AdminFeature.values().length && fees == FeesLevel.SETUP);
    }

    private static Map<String, Object> describe(AdminAccess row) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("fees", row == null ? FeesLevel.NONE.name() : row.getFeesLevel().name());
        values.put("features", row == null ? List.of() : row.on().stream().map(Enum::name).sorted().toList());
        return values;
    }

    public static Set<AdminFeature> parse(List<String> names) {
        Set<AdminFeature> on = EnumSet.noneOf(AdminFeature.class);
        for (String name : names == null ? List.<String>of() : names) {
            try {
                on.add(AdminFeature.valueOf(name));
            } catch (IllegalArgumentException e) {
                throw new BusinessRuleException("Unknown switch: " + name);
            }
        }
        return on;
    }
}
