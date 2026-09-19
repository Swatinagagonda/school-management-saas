package com.schoolmanagement.iam.role;

import com.schoolmanagement.common.audit.BaseEntity;
import com.schoolmanagement.iam.permission.Permission;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A named bundle of permissions.
 *
 * <p>Endpoints never check for a role. They check for a <em>permission</em>,
 * and a role is only how permissions are grouped for convenience. That
 * indirection is what allows a school to define its own role, and allows
 * PARENT and STUDENT to be added later, without changing any Java.
 *
 * <p>{@code schoolId} is null for system roles, which every school shares.
 * It is a raw Long rather than a {@code School} association because roles are
 * loaded on every authenticated request: a join to fetch a school we do not
 * use would be pure cost.
 */
@Entity
@Table(name = "roles")
public class Role extends BaseEntity {

    @Column(name = "school_id")
    private Long schoolId;

    @Column(name = "code", nullable = false, length = 40, updatable = false)
    private String code;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "description", length = 200)
    private String description;

    /** System roles are seeded by migration and cannot be deleted by a school. */
    @Column(name = "is_system", nullable = false)
    private boolean system;

    /**
     * One of the few {@code @ManyToMany} associations in this codebase.
     *
     * <p>Justified here: the set is small (tens of rows), it is genuinely a
     * many-to-many with no attributes of its own, and it is needed in full
     * whenever a role is loaded for an authorisation decision.
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "role_permissions",
            joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    protected Role() {
        // Required by JPA.
    }

    public Role(Long schoolId, String code, String name, String description, boolean system) {
        this.schoolId = schoolId;
        this.code = code;
        this.name = name;
        this.description = description;
        this.system = system;
    }

    /** Permission codes granted by this role. */
    public Set<String> permissionCodes() {
        return permissions.stream().map(Permission::getCode).collect(Collectors.toSet());
    }

    public Long getSchoolId() {
        return schoolId;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isSystem() {
        return system;
    }

    public Set<Permission> getPermissions() {
        return permissions;
    }

    public void setPermissions(Set<Permission> permissions) {
        this.permissions = permissions;
    }
}
