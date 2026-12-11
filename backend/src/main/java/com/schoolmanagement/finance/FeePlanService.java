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
    private final StudentFeePlanRepository studentPlans;
    private final InvoiceService invoices;
    private final com.schoolmanagement.people.student.StudentRepository students;

    public FeePlanService(FeeSettingsRepository settingsRepository, AcademicStructureService academics,
                          StudentFeePlanRepository studentPlans, InvoiceService invoices,
                          com.schoolmanagement.people.student.StudentRepository students) {
        this.settingsRepository = settingsRepository;
        this.academics = academics;
        this.studentPlans = studentPlans;
        this.invoices = invoices;
        this.students = students;
    }

    // ------------------------------------------------ one student's plan (steps 6 and 7)

    @Transactional(readOnly = true)
    public com.schoolmanagement.finance.dto.StudentPlan.View studentPlan(java.util.UUID studentId) {
        AcademicSession session = academics.requireCurrentSession();
        com.schoolmanagement.people.student.Student student = student(studentId);
        FeeSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new);
        StudentFeePlan row = studentPlans.findByStudentIdAndSessionId(student.getId(), session.getId()).orElse(null);
        InvoiceService.YearShare share = invoices.yearShare(studentId);
        java.math.BigDecimal year = share == null ? null : share.toPay();
        return new com.schoolmanagement.finance.dto.StudentPlan.View(
                row == null ? settings.getDefaultPlan() : row.getPlan(), row != null, settings.getAllowedPlans(),
                year == null ? null : Money.format(year),
                row == null ? java.util.List.of() : row.getParts().stream()
                        .map(p -> new com.schoolmanagement.finance.dto.StudentPlan.Part(p.getAmount(), p.getDueDate())).toList(),
                invoices.billedThisYear(student.getId(), session.getId()),
                share == null ? null : new com.schoolmanagement.finance.dto.StudentPlan.Year(
                        Money.format(share.yearFees()), Money.format(share.monthsAmount()), Money.format(share.discount()),
                        share.from().toString(), share.to().toString(), share.monthsLeft(), share.monthsInYear()));
    }

    /**
     * Chooses a student's plan for this school year. A school plan must be one the school allows; an own plan's
     * parts must add up exactly to the year to pay, fall due inside the school year in order, one part a month, from
     * the month the student joined. Never once a bill was made this school year: the year would be billed twice.
     */
    @Transactional
    public com.schoolmanagement.finance.dto.StudentPlan.View choose(java.util.UUID studentId,
                                                                    com.schoolmanagement.finance.dto.StudentPlan.Choice choice) {
        AcademicSession session = academics.requireCurrentSession();
        com.schoolmanagement.people.student.Student student = student(studentId);
        FeeSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new);
        if (invoices.billedThisYear(student.getId(), session.getId())) {
            throw new BusinessRuleException("%s already has a fee bill this school year, so the plan cannot change now."
                    .formatted(student.fullName()));
        }
        java.math.BigDecimal year = invoices.yearToPay(studentId);
        if (year == null) {
            throw new BusinessRuleException("%s's class fees are not yearly amounts, so no plan applies."
                    .formatted(student.fullName()));
        }
        java.util.List<com.schoolmanagement.finance.dto.StudentPlan.Part> parts =
                choice.parts() == null ? java.util.List.of() : choice.parts();
        if (choice.plan() == FeePlan.OWN) {
            checkOwnParts(parts, year, session, student);
        } else if (!settings.getAllowedPlans().contains(choice.plan())) {
            throw new BusinessRuleException("The school does not offer %s.".formatted(choice.plan().label()));
        }
        StudentFeePlan row = studentPlans.findByStudentIdAndSessionId(student.getId(), session.getId())
                .orElseGet(() -> new StudentFeePlan(student, session, choice.plan()));
        row.setPlan(choice.plan());
        java.util.List<StudentFeePlanPart> newParts = new java.util.ArrayList<>();
        if (choice.plan() == FeePlan.OWN) {
            for (int i = 0; i < parts.size(); i++) {
                newParts.add(new StudentFeePlanPart(row, i + 1, parts.get(i).amount(), parts.get(i).dueDate()));
            }
        }
        row.setParts(newParts);
        studentPlans.save(row);
        return studentPlan(studentId);
    }

    private static void checkOwnParts(java.util.List<com.schoolmanagement.finance.dto.StudentPlan.Part> parts,
                                      java.math.BigDecimal year, AcademicSession session,
                                      com.schoolmanagement.people.student.Student student) {
        if (parts.isEmpty()) {
            throw new BusinessRuleException("An own plan needs at least one part.");
        }
        java.math.BigDecimal sum = parts.stream().map(com.schoolmanagement.finance.dto.StudentPlan.Part::amount)
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        if (sum.compareTo(year) != 0) {
            throw new BusinessRuleException("The parts add up to %s, but the year to pay is %s. They must match exactly."
                    .formatted(Money.format(sum), Money.format(year)));
        }
        YearMonth first = YearMonth.from(session.getStartDate());
        YearMonth joined = student.getAdmissionDate() == null ? first : YearMonth.from(student.getAdmissionDate());
        YearMonth earliest = joined.isBefore(first) ? first : joined;
        YearMonth previous = null;
        for (var part : parts) {
            if (part.amount().scale() > 2) {
                throw new BusinessRuleException("Amounts have at most two decimals (paise).");
            }
            if (part.dueDate().isBefore(session.getStartDate()) || part.dueDate().isAfter(session.getEndDate())) {
                throw new BusinessRuleException("Every due date must be inside this school year.");
            }
            YearMonth month = YearMonth.from(part.dueDate());
            if (month.isBefore(earliest)) {
                throw new BusinessRuleException("A part cannot be due before the student joined.");
            }
            if (previous != null && !month.isAfter(previous)) {
                throw new BusinessRuleException("Parts must be in order, one a month.");
            }
            previous = month;
        }
    }

    private com.schoolmanagement.people.student.Student student(java.util.UUID id) {
        return students.findByUuid(id)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> com.schoolmanagement.common.error.ResourceNotFoundException.of("Student", id));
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
