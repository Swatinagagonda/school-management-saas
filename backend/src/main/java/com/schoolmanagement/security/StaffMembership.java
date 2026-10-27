package com.schoolmanagement.security;

import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Whether a login is linked to a staff record: someone who works here, as
 * opposed to an office-only account such as the administrator created when
 * the school registered. Screens that are about "your own" staff record --
 * My leave -- are offered only to staff members.
 *
 * <p>Asked at sign-in, before the school is known, so like
 * {@link StudentAccountStanding} it reads in a short transaction of its own,
 * begun under the account's school, so row-level security is satisfied.
 */
@Service
public class StaffMembership {

    private final StaffRepository staff;
    private final TransactionTemplate ownReadOnlyTransaction;

    public StaffMembership(StaffRepository staff, PlatformTransactionManager transactionManager) {
        this.staff = staff;
        this.ownReadOnlyTransaction = new TransactionTemplate(transactionManager);
        this.ownReadOnlyTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.ownReadOnlyTransaction.setReadOnly(true);
    }

    public boolean isStaffMember(User user) {
        if (user.getSchoolId() == null || user.getId() == null) {
            return false;
        }
        return TenantContext.runAs(user.getSchoolId(), () -> Boolean.TRUE.equals(ownReadOnlyTransaction.execute(status ->
                staff.findByUserId(user.getId()).filter(s -> s.getDeletedAt() == null).isPresent())));
    }
}
