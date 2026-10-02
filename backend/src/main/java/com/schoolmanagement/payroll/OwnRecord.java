package com.schoolmanagement.payroll;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.security.CurrentUser;
import org.springframework.stereotype.Component;

/**
 * Nobody acts on their own pay (Phase 16 review, finding 1).
 *
 * <p>Without this, an accountant could add a bonus to their own salary slip,
 * issue it and mark it paid, or record a repayment by hand that closes their
 * own loan with no money changing hands. It applies to every role, school
 * admins included (owner decision, 2026-10-02): someone else must do it.
 *
 * <p>"Own" means the staff record linked to the signed-in login. Generating a
 * slip is not covered -- it is worked out, not chosen -- and neither is asking
 * for a loan, which a school admin must still approve.
 */
@Component
public class OwnRecord {

    private final CurrentUser currentUser;

    public OwnRecord(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    /** Whether this staff member is the person signed in. */
    public boolean isMine(Staff staff) {
        User user = staff.getUser();
        Long me = currentUser.id();
        return user != null && me != null && me.equals(user.getId());
    }

    /** @param action what someone else must do, as in "someone else must issue it" */
    void refuseOwnSlip(SalarySlip slip, String action) {
        if (isMine(slip.getStaff())) {
            throw new BusinessRuleException("This is your own salary slip; someone else must %s it.".formatted(action));
        }
    }

    void refuseOwnLoan(StaffLoan loan, String action) {
        if (isMine(loan.getStaff())) {
            throw new BusinessRuleException("This is your own loan; someone else must %s.".formatted(action));
        }
    }
}
