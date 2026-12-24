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

    /**
     * What a school administrator may grant through the staff screens.
     *
     * <p>PRINCIPAL and OFFICE_CLERK (V31) belong here: a role the database
     * knows about but no provisioning path may grant is not a role anybody
     * can hold. SUPER_ADMIN stays out, as it always has -- a school
     * administrator must not be able to mint a platform operator.
     */
    STAFF(Set.of("SCHOOL_ADMIN", "PRINCIPAL", "TEACHER", "ACCOUNTANT", "OFFICE_CLERK", "STAFF", "DRIVER")),

    /** What portal provisioning may grant. */
    PORTAL(Set.of("PARENT", "STUDENT"));

    /**
     * The same list as {@link #STAFF}, as a Bean Validation pattern.
     *
     * <p>An annotation needs a compile-time constant, so this cannot be
     * built from the set above. It lives here rather than in the DTO so the
     * two are at least in one file, and
     * {@code RoleBoundaryTest.theValidationPatternMatchesTheAllowList} fails
     * if they ever disagree -- which they did when V31 added two roles to
     * the set and left the pattern behind, making the roles ungrantable.
     */
    public static final String STAFF_PATTERN =
            "^(SCHOOL_ADMIN|PRINCIPAL|TEACHER|ACCOUNTANT|OFFICE_CLERK|STAFF|DRIVER)$";

    /** The same list again, for a message a person has to read. */
    public static final String STAFF_MESSAGE =
            "Role must be one of SCHOOL_ADMIN, PRINCIPAL, TEACHER, ACCOUNTANT, OFFICE_CLERK, STAFF or DRIVER";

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
