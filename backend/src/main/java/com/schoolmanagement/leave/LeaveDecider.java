package com.schoolmanagement.leave;

import com.schoolmanagement.communication.AudienceRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Collection;

/**
 * Who decides the school's leave (owner, 2026-12-07, option b): the principal decides staff leave, and student
 * leave when the class teacher is away. A school admin with "Approve leave" decides only in a school with no active
 * principal, as in a village school run by one admin, or while every principal is marked away ({@link PrincipalAway}). Class teachers decide their own class's student leave as
 * before; that rule is in {@link StudentLeaveService}.
 */
@Component
public class LeaveDecider {

    private final CurrentUser currentUser;
    private final AudienceRepository audiences;
    private final TransactionTemplate ownReadOnlyTransaction;
    /** "Principal away" (owner, 2026-12-07): while every principal is away, the admins decide. */
    private final PrincipalAway away;

    public LeaveDecider(CurrentUser currentUser, AudienceRepository audiences, PlatformTransactionManager transactionManager,
                        PrincipalAway away) {
        this.currentUser = currentUser;
        this.audiences = audiences;
        this.away = away;
        this.ownReadOnlyTransaction = new TransactionTemplate(transactionManager);
        this.ownReadOnlyTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.ownReadOnlyTransaction.setReadOnly(true);
    }

    /** Whether the signed-in person decides the school's leave: the principal, or an admin where there is none. */
    public boolean decidesSchoolLeave() {
        if (!currentUser.has("leave:approve")) {
            return false;
        }
        boolean principal = currentUser.principal().map(p -> p.rolesAsList().contains("PRINCIPAL")).orElse(false);
        return principal || away.principalsHere(TenantContext.require()).isEmpty();
    }

    /** The same, for an account being signed in (the menu's "Leave requests"); read in its own short transaction. */
    public boolean decidesSchoolLeave(Long schoolId, Collection<String> roles, Collection<String> permissions) {
        if (schoolId == null || !permissions.contains("leave:approve")) {
            return false;
        }
        if (roles.contains("PRINCIPAL")) {
            return true;
        }
        return TenantContext.runAs(schoolId, () -> Boolean.TRUE.equals(ownReadOnlyTransaction.execute(status ->
                away.principalsHere(schoolId).isEmpty())));
    }
}
