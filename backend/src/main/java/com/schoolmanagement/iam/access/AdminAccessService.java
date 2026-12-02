package com.schoolmanagement.iam.access;

import com.schoolmanagement.common.audit.AuditLogService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.ImageUpload;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.platform.campus.CampusRepository;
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
 *
 * <p>Owner, 2026-12-01, like the video the owner sent: smaller switches in groups. Adding an admin and their
 * sign-in are {@link AdminAccounts}: kept apart, as this service is part of every request's sign-in check.
 */
@Service
public class AdminAccessService {

    public static final String SCHOOL_ADMIN = "SCHOOL_ADMIN";
    public static final String ACCESS_CHANGED = "ADMIN_ACCESS_CHANGED";

    /** One admin account and what is switched on for it, and "Admin of" (null campus: All campuses). */
    public record AdminView(UUID id, String name, String email, String phone, boolean active, List<String> features,
                            boolean everything, String photoUrl, UUID campusId, String campusName) {
    }

    /** What a person really has: their permissions, and the campus they are limited to (null: all campuses). */
    public record Access(Set<String> permissions, Long campusId) {
    }


    private final AdminAccessRepository repository;
    private final AdminAccessReader reader;
    private final UserRepository users;
    private final AuditLogService audit;
    private final CampusRepository campuses;
    private final NoCampusCounter noCampus;

    public AdminAccessService(AdminAccessRepository repository, AdminAccessReader reader, UserRepository users,
                              AuditLogService audit, CampusRepository campuses, NoCampusCounter noCampus) {
        this.noCampus = noCampus;
        this.repository = repository;
        this.reader = reader;
        this.users = users;
        this.audit = audit;
        this.campuses = campuses;
    }

    // =====================================================================
    // Applying the choices: every request, and sign-in
    // =====================================================================

    /** The permissions this person really has: all of them, but a school admin's are cut to what is switched on. */
    public Set<String> effectivePermissions(User user) {
        return access(user).permissions();
    }

    /**
     * The permissions this person really has, and the campus they are limited to. Only a school admin is limited,
     * and only as the principal chose: what is switched on, and "Admin of" (V69). A branch admin never has the
     * whole-school switches (Settings, AI), even if a row says so.
     */
    public Access access(User user) {
        Role adminRole = user.getRoles().stream()
                .filter(r -> r.getSchoolId() == null && SCHOOL_ADMIN.equals(r.getCode()))
                .findFirst().orElse(null);
        if (adminRole == null || user.getSchoolId() == null) {
            return new Access(user.permissionCodes(), null);
        }
        Optional<AdminAccess> access = TenantContext.get().filter(t -> t.equals(user.getSchoolId())).isPresent()
                // This request's transaction began with the school in view.
                ? repository.findByUserId(user.getId())
                // Sign-in: no school in view yet; read it in a transaction that has it.
                : TenantContext.runAs(user.getSchoolId(), () -> reader.read(user.getId()));
        Set<AdminFeature> on = access.map(AdminAccess::on).orElseGet(() -> EnumSet.noneOf(AdminFeature.class));
        Long campusId = access.map(AdminAccess::getCampusId).orElse(null);
        if (campusId != null) {
            on.removeAll(AdminFeature.WHOLE_SCHOOL);
        }

        Set<String> permissions = new LinkedHashSet<>();
        for (Role role : user.getRoles()) {
            if (role != adminRole) {
                permissions.addAll(role.permissionCodes());
            }
        }
        permissions.addAll(AdminFeature.effective(adminRole.permissionCodes(), on));
        return new Access(permissions, campusId);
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

    /** The whole Admin access page: the admins, the switches, the campuses, and who has no campus. */
    @Transactional(readOnly = true)
    public AdminAccessController.AdminAccessPage page() {
        List<AdminAccessController.SwitchGroup> groups = java.util.Arrays.stream(AdminFeature.Group.values())
                .map(g -> new AdminAccessController.SwitchGroup(g.name(), g.label(), g == AdminFeature.Group.GENERAL,
                        java.util.Arrays.stream(AdminFeature.values()).filter(f -> f.group() == g)
                                .map(f -> new AdminAccessController.Switch(f.name(), f.label(), f.description())).toList()))
                .toList();
        return new AdminAccessController.AdminAccessPage(list(), groups,
                openCampuses().stream().map(c -> new AdminAccessController.CampusChoice(c.getUuid(), c.getName())).toList(),
                AdminFeature.WHOLE_SCHOOL.stream().map(Enum::name).sorted().toList(),
                new AdminAccessController.NoCampus(noCampus.students(), noCampus.staff()));
    }

    /** Switches one admin's features on or off, and sets "Admin of". Recorded with who did it. */
    @Transactional
    public AdminView change(UUID adminId, Set<AdminFeature> on, UUID campusId) {
        User admin = admin(adminId);
        Long campus = campusOf(campusId);
        if (campus != null && on.stream().anyMatch(AdminFeature.WHOLE_SCHOOL::contains)) {
            throw new BusinessRuleException("Settings and AI change things for every campus, so they cannot be "
                    + "switched on for an admin of one campus.");
        }
        AdminAccess row = repository.findByUserId(admin.getId()).orElse(null);
        Map<String, Object> before = describe(row);
        if (row == null) {
            row = new AdminAccess(admin.getId(), on);
        } else {
            row.change(on);
        }
        row.setCampusId(campus);
        repository.save(row);
        audit.record(ACCESS_CHANGED, "USER", admin.getUuid().toString(), before, describe(row));
        return view(admin, row);
    }

    /** The first admin of a new school keeps everything: nobody else could switch anything on yet. */
    @Transactional
    public void grantEverything(Long adminUserId) {
        AdminAccess row = repository.findByUserId(adminUserId).orElse(null);
        Set<AdminFeature> all = AdminFeature.everything();
        if (row == null) {
            repository.save(new AdminAccess(adminUserId, all));
        } else {
            row.change(all);
        }
    }

    // =====================================================================

    /** One of this school's admin accounts, or not found. */
    User admin(UUID adminId) {
        return users.findByUuid(adminId)
                .filter(u -> TenantContext.require().equals(u.getSchoolId()))
                .filter(u -> u.getRoles().stream().anyMatch(r -> r.getSchoolId() == null && SCHOOL_ADMIN.equals(r.getCode())))
                .orElseThrow(() -> ResourceNotFoundException.of("Admin", adminId));
    }

    /** The public id of the campus a person is limited to, for the sign-in answer; null for all campuses. */
    public UUID campusUuid(User user, Long campusId) {
        if (campusId == null || user.getSchoolId() == null) {
            return null;
        }
        return TenantContext.get().filter(t -> t.equals(user.getSchoolId())).isPresent()
                ? campuses.findById(campusId).map(Campus::getUuid).orElse(null)
                : TenantContext.runAs(user.getSchoolId(), () -> reader.campusUuid(campusId));
    }

    /** "Admin of": one of this school's open campuses, or null for All campuses. Another school's is not found. */
    Long campusOf(UUID campusId) {
        if (campusId == null) {
            return null;
        }
        Campus campus = campuses.findByUuid(campusId)
                .filter(c -> TenantContext.require().equals(c.getSchoolId()))
                .filter(Campus::isActive)
                .orElseThrow(() -> ResourceNotFoundException.of("Campus", campusId));
        return campus.getId();
    }

    /** The school's open campuses, for "Admin of". */
    @Transactional(readOnly = true)
    public List<Campus> openCampuses() {
        return campuses.findAllByActiveTrueOrderByNameAsc();
    }

    /** What the page shows for this admin: their saved switches, or none. */
    AdminView view(User admin) {
        return view(admin, repository.findByUserId(admin.getId()).orElse(null));
    }

    private AdminView view(User admin, AdminAccess row) {
        Set<AdminFeature> on = row == null ? EnumSet.noneOf(AdminFeature.class) : row.on();
        Campus campus = row == null || row.getCampusId() == null ? null : campuses.findById(row.getCampusId()).orElse(null);
        return new AdminView(admin.getUuid(), admin.fullName().strip(), admin.getEmail(), admin.getPhone(),
                admin.getStatus().permitsLogin(), on.stream().map(Enum::name).sorted().toList(),
                on.containsAll(AdminFeature.everything()),
                ImageUpload.apiPath("/admin-access/" + admin.getUuid() + "/photo", admin.getPhotoUrl()),
                campus == null ? null : campus.getUuid(), campus == null ? null : campus.getName());
    }

    private static Map<String, Object> describe(AdminAccess row) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("features", row == null ? List.of() : row.on().stream().map(Enum::name).sorted().toList());
        values.put("campusId", row == null ? null : row.getCampusId());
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
        if (on.containsAll(AdminFeature.DASHBOARD_CHOICES)) {
            throw new BusinessRuleException("Dashboard details is one choice: Full school figures or Self collection, not both.");
        }
        return on;
    }
}
