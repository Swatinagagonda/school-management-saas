package com.schoolmanagement.people.staff;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.security.CurrentUser;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Who may give the top roles (owner, 2026-12-07): the provider (Super Admin) gives a school its principal; inside
 * the school only the principal makes someone a Principal or an Admin, or changes the role of one. Admins still
 * add teachers, office staff and the others.
 */
@Component
public class TopRoles {

    static final Set<String> TOP = Set.of("PRINCIPAL", "SCHOOL_ADMIN");

    private final CurrentUser currentUser;

    public TopRoles(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    /** Whether the signed-in person may give this role (or take it away). */
    public boolean mayGive(String roleCode) {
        if (!TOP.contains(roleCode)) {
            return true;
        }
        return currentUser.has("platform:manage")
                || currentUser.principal().map(p -> p.rolesAsList().contains("PRINCIPAL")).orElse(false);
    }

    public void check(String roleCode) {
        if (!mayGive(roleCode)) {
            throw new BusinessRuleException("Only the principal can give or change the Principal or Admin role.");
        }
    }
}
