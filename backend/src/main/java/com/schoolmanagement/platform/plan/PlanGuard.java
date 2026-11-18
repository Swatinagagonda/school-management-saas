package com.schoolmanagement.platform.plan;

import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the current school's plan allows (owner, 2026-11-07): the staff limit
 * and the feature switches, as the Super Admin set them. Checked where the
 * thing is started -- adding staff, making a portal account, switching on
 * online payments, asking the AI -- never by hiding a page alone.
 */
@Component
public class PlanGuard {

    private final SchoolRepository schools;

    public PlanGuard(SchoolRepository schools) {
        this.schools = schools;
    }

    @Transactional(readOnly = true)
    public Plan currentPlan() {
        Long schoolId = TenantContext.require();
        return schools.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId))
                .getPlan();
    }

    @Transactional(readOnly = true)
    public boolean has(PlanFeature feature) {
        return currentPlan().hasFeature(feature);
    }

    // Read-only transaction (2026-11-13): the plan's name, features and limits
    // load lazily, so outside one a caller with no transaction of its own got a
    // LazyInitializationException (a 500) instead of this polite refusal.
    @Transactional(readOnly = true)
    public void requireFeature(PlanFeature feature) {
        Plan plan = currentPlan();
        if (!plan.hasFeature(feature)) {
            throw new PlanLimitException("Your %s plan does not include %s. Contact us to upgrade."
                    .formatted(plan.getName(), feature.label()));
        }
    }

    /** @param countAfter active staff once this one is added */
    @Transactional(readOnly = true)
    public void requireStaffRoom(long countAfter) {
        Plan plan = currentPlan();
        if (!plan.allowsStaffCount(countAfter)) {
            throw new PlanLimitException("The %s plan allows %d staff. Contact us to upgrade to add more."
                    .formatted(plan.getName(), plan.getMaxStaff()));
        }
    }

    /** 402 Payment Required: a subscription limit, not a permission failure. */
    public static class PlanLimitException extends ApiException {
        public PlanLimitException(String message) {
            super(HttpStatus.PAYMENT_REQUIRED, ErrorCode.PLAN_LIMIT_EXCEEDED, message);
        }
    }
}
