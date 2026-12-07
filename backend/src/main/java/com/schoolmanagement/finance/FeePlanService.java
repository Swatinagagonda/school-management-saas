package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.dto.PlanSettings;
import com.schoolmanagement.platform.session.AcademicSession;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.Set;

/**
 * Payment plans (owner, 2026-12-07): the school's plan settings. Students' plans are read by billing through
 * {@link StudentFeePlanRepository}; a student without one is on the school's default plan.
 */
@Service
public class FeePlanService {

    private final FeeSettingsRepository settingsRepository;
    private final AcademicStructureService academics;

    public FeePlanService(FeeSettingsRepository settingsRepository, AcademicStructureService academics) {
        this.settingsRepository = settingsRepository;
        this.academics = academics;
    }

    @Transactional(readOnly = true)
    public PlanSettings settings() {
        return toDto(settingsRepository.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new));
    }

    /**
     * Saves the plans. The default must be allowed; Two terms needs both term dates, in order, inside this school
     * year; Monthly's billing months must fit in the school year. Own plans (typed for one family) are always
     * possible and are not part of this list.
     */
    @Transactional
    public PlanSettings update(PlanSettings request) {
        Set<FeePlan> allowed = request.allowed();
        if (allowed.contains(FeePlan.OWN) || request.defaultPlan() == FeePlan.OWN) {
            throw new BusinessRuleException("An own plan is typed in for one family; it is not a school plan.");
        }
        if (!allowed.contains(request.defaultPlan())) {
            throw new BusinessRuleException("The default plan must be one of the allowed plans.");
        }
        AcademicSession session = academics.requireCurrentSession();
        YearMonth first = YearMonth.from(session.getStartDate());
        YearMonth last = YearMonth.from(session.getEndDate());
        if (first.plusMonths(request.billingMonths() - 1L).isAfter(last)) {
            throw new BusinessRuleException("%d billing months do not fit in this school year (%s to %s)."
                    .formatted(request.billingMonths(), first, last));
        }
        if (allowed.contains(FeePlan.TWO_TERMS)) {
            if (request.term1Due() == null || request.term2Due() == null) {
                throw new BusinessRuleException("Two terms needs both term due dates.");
            }
            if (!request.term1Due().isBefore(request.term2Due())) {
                throw new BusinessRuleException("Term 1 must be due before Term 2.");
            }
            if (request.term1Due().isBefore(session.getStartDate()) || request.term2Due().isAfter(session.getEndDate())) {
                throw new BusinessRuleException("Both term dates must be inside this school year.");
            }
        }
        FeeSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new);
        settings.setAllowedPlans(allowed);
        settings.setDefaultPlan(request.defaultPlan());
        settings.setBillingMonths(request.billingMonths());
        settings.setTerm1Due(request.term1Due());
        settings.setTerm2Due(request.term2Due());
        return toDto(settingsRepository.save(settings));
    }

    private static PlanSettings toDto(FeeSettings s) {
        return new PlanSettings(s.getAllowedPlans(), s.getDefaultPlan(), s.getBillingMonths(), s.getTerm1Due(), s.getTerm2Due());
    }
}
