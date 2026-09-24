package com.schoolmanagement.iam.account;

import java.util.Set;

/**
 * The roles each provisioning path may grant.
 *
 * <p>Two lists, deliberately disjoint, and neither contains
 * {@code SUPER_ADMIN}. A role is granted only if the caller's own list names
 * it, so a request can never ask for more than its path allows:
 *
 * <ul>
 *   <li>the staff path cannot mint a parent or a student -- those accounts
 *       exist only through the portal path, which links them to a guardian
 *       or student row and so to the children they may see;</li>
 *   <li>the portal path cannot mint an administrator, a teacher, or a
 *       platform operator -- one field in a portal request must never be a
 *       way into the staff screens.</li>
 * </ul>
 *
 * <p>An enum rather than two loose constants so a caller has to say which
 * path it is, and cannot pass a list it assembled itself.
 */
public enum RoleAllowList {

    /** What a school administrator may grant through the staff screens. */
    STAFF(Set.of("SCHOOL_ADMIN", "TEACHER", "ACCOUNTANT", "STAFF")),

    /** What portal provisioning may grant. */
    PORTAL(Set.of("PARENT", "STUDENT"));

    private final Set<String> roleCodes;

    RoleAllowList(Set<String> roleCodes) {
        this.roleCodes = roleCodes;
    }

    public boolean permits(String roleCode) {
        return roleCode != null && roleCodes.contains(roleCode);
    }

    public Set<String> roleCodes() {
        return roleCodes;
    }
}
