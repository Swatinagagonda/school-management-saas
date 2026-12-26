package com.schoolmanagement.finance;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.numbering.NumberSequenceService;
import com.schoolmanagement.finance.dto.BillingMonth;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesResponse;
import com.schoolmanagement.finance.dto.InvoiceItemResponse;
import com.schoolmanagement.finance.dto.FirstBillPreview;
import com.schoolmanagement.finance.dto.FirstMonthCheck;
import com.schoolmanagement.finance.dto.InvoiceResponse;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.VoidInvoiceRequest;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.session.AcademicSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.schoolmanagement.people.enrollment.ClassScope;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Invoicing (FEE-4 .. FEE-7).
 *
 * <p><strong>Generation is idempotent (FEE-5)</strong>, and that is the single
 * most important property in this class. A clerk who clicks "generate" twice,
 * or a run that is retried after a timeout, must not bill a parent twice.
 *
 * <p>It is guaranteed two ways. The fast path loads the set of students already
 * invoiced for the period in one query and skips them. The guarantee is
 * {@code uq_invoices_student_period}: if two runs race past the fast path, the
 * second INSERT is rejected by PostgreSQL rather than producing a duplicate.
 * The service catches that and counts it as a skip, so a concurrent double-run
 * is indistinguishable from a sequential one.
 *
 * <p>Money is {@link BigDecimal} end to end and every derived total is
 * additionally verified by a CHECK constraint, so arithmetic that drifts fails
 * at the INSERT instead of producing a balance a parent later disputes.
 */
@Service
public class InvoiceService {

    private static final Logger log = LoggerFactory.getLogger(InvoiceService.class);

    /** A guard against a runaway request, not a business rule. */
    private static final int MAX_STUDENTS_PER_RUN = 5000;

    private final InvoiceRepository invoiceRepository;
    private final FeeStructureRepository structureRepository;
    private final StudentConcessionRepository concessionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final AcademicStructureService academics;
    private final NumberSequenceService numbering;
    private final LateFeeService lateFees;
    private final SchoolClock clock;
    /** Who takes which optional fee (owner, 2026-12-07; V78): only they are billed it. */
    private final StudentOptionalFeeRepository optionalFees;
    /** Payment plans (owner, 2026-12-07; V79): the school's settings and each student's plan. */
    private final FeeSettingsRepository feeSettings;
    private final StudentFeePlanRepository studentPlans;

    /** NOT-4. Announces a completed run; knows nothing about who is told. */
    private final ApplicationEventPublisher events;

    public InvoiceService(InvoiceRepository invoiceRepository,
                          FeeStructureRepository structureRepository,
                          StudentConcessionRepository concessionRepository,
                          EnrollmentRepository enrollmentRepository,
                          StudentRepository studentRepository,
                          AcademicStructureService academics,
                          NumberSequenceService numbering,
                          LateFeeService lateFees,
                          SchoolClock clock,
                          ApplicationEventPublisher events,
                          StudentOptionalFeeRepository optionalFees,
                          FeeSettingsRepository feeSettings,
                          StudentFeePlanRepository studentPlans) {
        this.invoiceRepository = invoiceRepository;
        this.structureRepository = structureRepository;
        this.concessionRepository = concessionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.studentRepository = studentRepository;
        this.academics = academics;
        this.numbering = numbering;
        this.lateFees = lateFees;
        this.clock = clock;
        this.events = events;
        this.optionalFees = optionalFees;
        this.feeSettings = feeSettings;
        this.studentPlans = studentPlans;
    }

    // =====================================================================
    // Have this month's and last month's bills been made? (read only)
    // =====================================================================

    /**
     * Last month and this month, each with whether the fee setup has anything due then and whether any fee
     * bills exist (owner, 2026-11-02). "Due" is decided exactly as making the bills decides it: an active
     * structure's automatically billed item whose frequency falls in that month of the school year, so a
     * quarterly or termly school is not warned about its off months. Months outside the school year are left
     * out; no current school year, nothing.
     */
    @Transactional(readOnly = true)
    public List<BillingMonth> billingCheck() {
        AcademicSession session = currentSessionOrNull();
        if (session == null) {
            return List.of();
        }
        List<FeeStructure> structures = structureRepository.findBySession(session.getId()).stream()
                .filter(FeeStructure::isActive)
                .toList();
        List<FeeStructureItem> items = structures.isEmpty() ? List.of()
                : structureRepository.findItemsForStructures(structures.stream().map(FeeStructure::getId).toList());

        YearMonth thisMonth = YearMonth.from(clock.today());
        YearMonth first = YearMonth.from(session.getStartDate());
        YearMonth last = YearMonth.from(session.getEndDate());
        List<BillingMonth> months = new ArrayList<>();
        for (YearMonth month : List.of(thisMonth.minusMonths(1), thisMonth)) {
            if (month.isBefore(first) || month.isAfter(last)) {
                continue;
            }
            int monthIndex = monthIndexWithinSession(session, month);
            // Due only if someone had joined by the month's end (owner, 2026-12-26): a school whose
            // students all joined in December is not told its November bills are missing.
            boolean due = items.stream()
                    .anyMatch(item -> item.getFeeHead().getHeadType().isAutomaticallyBilled()
                            && item.getFrequency().billableInMonth(monthIndex))
                    && enrollmentRepository.countEnrolledJoinedBy(session.getId(), month.atEndOfMonth()) > 0;
            months.add(new BillingMonth(month.toString(), due,
                    invoiceRepository.existsBySessionIdAndBillingPeriod(session.getId(), month.toString())));
        }
        return months;
    }

    /**
     * Whether the year's one-time and annual items were billed (owner, 2026-12-07): they go on the first month's
     * bills only, so a school that skipped that month never charged them. Read only.
     */
    @Transactional(readOnly = true)
    public FirstMonthCheck firstMonthCheck() {
        AcademicSession session = currentSessionOrNull();
        if (session == null) {
            return new FirstMonthCheck(null, false, false, false);
        }
        List<FeeStructure> structures = structureRepository.findBySession(session.getId()).stream()
                .filter(FeeStructure::isActive)
                .toList();
        boolean yearly = !structures.isEmpty() && structureRepository
                .findItemsForStructures(structures.stream().map(FeeStructure::getId).toList()).stream()
                .anyMatch(item -> item.getFeeHead().getHeadType().isAutomaticallyBilled() && oneTimeOnFirstBill(item));
        YearMonth first = YearMonth.from(session.getStartDate());
        return new FirstMonthCheck(first.toString(), yearly,
                invoiceRepository.existsBySessionIdAndBillingPeriod(session.getId(), first.toString()),
                YearMonth.from(clock.today()).isAfter(first));
    }

    private AcademicSession currentSessionOrNull() {
        try {
            return academics.requireCurrentSession();
        } catch (BusinessRuleException noSession) {
            return null;
        }
    }

    // =====================================================================
    // Bulk generation (FEE-4, FEE-5)
    // =====================================================================

    @Transactional
    public GenerateInvoicesResponse generate(GenerateInvoicesRequest request) {
        return generate(request, null);
    }

    /**
     * "Pay next bill early" (owner, 2026-12-26): makes this one student's next fee bill now, so a family that has
     * paid everything can pay ahead. The next month after their latest bill this school year (this month if they
     * have none) that has fees due; the same rules as the monthly run, for one student. Nothing when the year has
     * no month left with fees due.
     */
    @Transactional
    public GenerateInvoicesResponse generateNext(UUID studentId) {
        AcademicSession session = academics.requireCurrentSession();
        Student student = studentRepository.findByUuid(studentId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        Enrollment enrollment = enrollmentRepository.findByStudentIdAndSessionId(student.getId(), session.getId())
                .orElseThrow(() -> new BusinessRuleException(
                        "%s is not enrolled this school year.".formatted(student.fullName())));
        YearMonth latest = invoiceRepository.findForStudent(student.getId()).stream()
                .filter(i -> !i.isVoided() && i.getSession().getId().equals(session.getId()))
                .map(i -> YearMonth.parse(i.getBillingPeriod()))
                .max(YearMonth::compareTo).orElse(null);
        YearMonth month = latest == null ? YearMonth.from(clock.today()) : latest.plusMonths(1);
        YearMonth first = YearMonth.from(session.getStartDate());
        if (month.isBefore(first)) {
            month = first;
        }
        YearMonth last = YearMonth.from(session.getEndDate());
        for (; !month.isAfter(last); month = month.plusMonths(1)) {
            GenerateInvoicesResponse made = generate(
                    new GenerateInvoicesRequest(month.toString(), clock.today(), null, null), List.of(enrollment));
            if (made.generated() > 0 || made.skippedNoStructure() > 0) {
                return made;
            }
        }
        // Not an exception (owner, 2026-12-26): paying ahead calls this in its own transaction, and a thrown rule
        // would mark that transaction for rollback even when caught.
        return new GenerateInvoicesResponse(last.toString(), 0, 0, 0, "0.00",
                List.of("%s has no fees left to bill this school year.".formatted(student.fullName())));
    }

    /** The latest month this student has a fee bill for this school year; null when none (owner, 2026-12-26). */
    @Transactional(readOnly = true)
    public YearMonth latestBilledMonth(UUID studentId) {
        AcademicSession session = academics.requireCurrentSession();
        Student student = studentRepository.findByUuid(studentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        return invoiceRepository.findForStudent(student.getId()).stream()
                .filter(i -> !i.isVoided() && i.getSession().getId().equals(session.getId()))
                .map(i -> YearMonth.parse(i.getBillingPeriod()))
                .max(YearMonth::compareTo).orElse(null);
    }

    private GenerateInvoicesResponse generate(GenerateInvoicesRequest request, List<Enrollment> only) {
        AcademicSession session = academics.requireCurrentSession();
        YearMonth period = parsePeriod(request.billingPeriod());

        List<Enrollment> cohort = only != null ? only : resolveCohort(request, session);
        if (cohort.isEmpty()) {
            return new GenerateInvoicesResponse(
                    request.billingPeriod(), 0, 0, 0, "0.00",
                    List.of("No enrolled students matched this selection."));
        }
        if (cohort.size() > MAX_STUDENTS_PER_RUN) {
            throw new BusinessRuleException(
                    "This run covers %d students, more than the %d-student limit. "
                            .formatted(cohort.size(), MAX_STUDENTS_PER_RUN)
                            + "Generate one class at a time.");
        }

        // FEE-5 fast path: one query tells us who already has an invoice for
        // this period, so a re-run does almost no work rather than attempting
        // hundreds of inserts and catching hundreds of violations.
        Set<Long> alreadyInvoiced = new HashSet<>(
                invoiceRepository.findStudentIdsInvoicedFor(session.getId(), request.billingPeriod()));

        // Concessions for the whole cohort in one query, not one per student.
        Map<Long, List<StudentConcession>> concessionsByStudent = loadConcessions(cohort, session);
        // Optional fees the cohort takes, in one query (owner, 2026-12-07).
        Set<String> taking = optionalChoices(cohort.stream().map(e -> e.getStudent().getId()).toList(), session);
        // Payment plans for yearly-amount lists, loaded once (owner, 2026-12-07).
        FeeSettings plans = feeSettings.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new);
        Map<Long, StudentFeePlan> planOf = plansOf(cohort.stream().map(e -> e.getStudent().getId()).toList(), session);

        // Structures and their items, also loaded once per run.
        Map<String, List<FeeStructureItem>> itemsByScope =
                loadStructureItems(cohort, session);

        int generated = 0;
        int skippedInvoiced = 0;
        int skippedNoStructure = 0;
        int skippedNotJoined = 0;
        BigDecimal totalBilled = BigDecimal.ZERO;
        List<String> warnings = new ArrayList<>();
        // Who THIS run billed, for the notification: a re-run bills only the
        // students an earlier run missed, and only their families hear of it.
        List<Long> invoicedStudentIds = new ArrayList<>();

        int monthIndex = monthIndexWithinSession(session, period);

        for (Enrollment enrollment : cohort) {
            Student student = enrollment.getStudent();

            if (alreadyInvoiced.contains(student.getId())) {
                skippedInvoiced++;
                continue;
            }

            // Not billed for a month that ended before they joined (owner, 2026-12-26).
            if (student.getAdmissionDate() != null && student.getAdmissionDate().isAfter(period.atEndOfMonth())) {
                skippedNotJoined++;
                continue;
            }

            List<FeeStructureItem> items = itemsByScope.get(scopeKey(enrollment));
            if (items == null || items.isEmpty()) {
                skippedNoStructure++;
                if (warnings.size() < 20) {
                    warnings.add("%s: no active fee structure for %s"
                            .formatted(student.fullName(),
                                    enrollment.getSchoolClass().getName()));
                }
                continue;
            }

            // A list of yearly amounts bills its one-time items as before and the rest by the student's plan.
            boolean yearly = isYearly(items);
            List<FeeStructureItem> due = items.stream()
                    .filter(item -> billedTo(item, student.getId(), taking))
                    .filter(item -> !yearly || item.getFrequency() == FeeFrequency.ONE_TIME)
                    .filter(item -> item.getFrequency().billableInMonth(monthIndex))
                    .toList();
            List<StudentConcession> concessions = concessionsByStudent.getOrDefault(student.getId(), List.of());
            PlanBill planBill = yearly
                    ? planBill(student, session, period, splitItems(items, student.getId(), taking), concessions,
                            request.issueDate(), plans, planOf.get(student.getId()))
                    : PlanBill.NONE;

            if (due.isEmpty() && planBill.lines().isEmpty()) {
                // Nothing falls due this month for this class -- a quarterly
                // structure in an off month. Not an error.
                continue;
            }

            Invoice invoice = buildInvoice(student, enrollment, session, request, period, due, concessions, planBill);

            invoiceRepository.save(invoice);
            invoicedStudentIds.add(student.getId());
            generated++;
            totalBilled = totalBilled.add(invoice.getNetAmount());
        }

        log.info("Invoice run for {}: {} generated, {} already invoiced, {} without a structure, {} not yet joined",
                request.billingPeriod(), generated, skippedInvoiced, skippedNoStructure, skippedNotJoined);
        if (skippedNotJoined > 0) {
            warnings.add(0, "%d %s joined after %s, so %s not billed for it."
                    .formatted(skippedNotJoined, skippedNotJoined == 1 ? "student" : "students",
                            period.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH),
                            skippedNotJoined == 1 ? "was" : "were"));
        }

        // NOT-4. Only when the run actually raised something. A re-run that
        // skipped every student because they were already invoiced (FEE-5) has
        // told nobody anything new, and announcing it would train families to
        // ignore the notification that matters.
        if (generated > 0) {
            events.publishEvent(new SystemEvents.InvoicesGenerated(
                    session.getSchoolId(), generated, request.billingPeriod(),
                    invoicedStudentIds));
        }

        return new GenerateInvoicesResponse(
                request.billingPeriod(), generated, skippedInvoiced, skippedNoStructure,
                Money.format(totalBilled), warnings);
    }

    /**
     * Builds one invoice, applying concessions line by line.
     *
     * <p>Discounts are applied per line rather than to the total, so the
     * invoice a parent reads adds up: each line shows its own discount and the
     * total is their sum. Applying a percentage to the total instead would
     * round once and leave the lines failing to reconcile with the footer.
     */
    private Invoice buildInvoice(Student student, Enrollment enrollment, AcademicSession session,
                                 GenerateInvoicesRequest request, YearMonth period,
                                 List<FeeStructureItem> due, List<StudentConcession> concessions) {
        return buildInvoice(student, enrollment, session, request, period, due, concessions, PlanBill.NONE);
    }

    /** The same, with the parts of a yearly-amount list the student's plan bills this month (owner, 2026-12-07). */
    private Invoice buildInvoice(Student student, Enrollment enrollment, AcademicSession session,
                                 GenerateInvoicesRequest request, YearMonth period,
                                 List<FeeStructureItem> due, List<StudentConcession> concessions, PlanBill planBill) {

        short dueDay = java.util.stream.Stream.concat(due.stream(), planBill.items().stream())
                .map(FeeStructureItem::getDueDayOfMonth)
                .min(Short::compare)
                .orElse((short) 10);

        // A term part is due on the term date the school set; otherwise the items' due day, as before.
        LocalDate dueDate = planBill.dueDate() != null
                ? planBill.dueDate()
                : period.atDay(Math.min(dueDay, period.lengthOfMonth()));
        // An invoice issued after its own due day would be born overdue.
        if (dueDate.isBefore(request.issueDate())) {
            dueDate = request.issueDate();
        }

        Invoice invoice = new Invoice(
                student, session,
                numbering.next(NumberSequenceService.INVOICE, "INV"),
                request.billingPeriod(), request.issueDate(), dueDate);

        invoice.setSchoolClass(enrollment.getSchoolClass());
        invoice.setCampus(student.getCampus());

        for (FeeStructureItem item : due) {
            BigDecimal amount = item.getAmount();
            BigDecimal discount = discountFor(concessions, item.getFeeHead(), amount,
                    request.issueDate());

            invoice.addItem(new InvoiceItem(
                    item.getFeeHead(),
                    // Copied, not joined: renaming the head next year must not
                    // rewrite what this invoice says it charged for.
                    item.getFeeHead().getName(),
                    amount, discount));
        }
        for (PlanLine line : planBill.lines()) {
            invoice.addItem(new InvoiceItem(line.head(), line.head().getName(), line.amount(), line.discount()));
        }

        return invoice;
    }

    // =====================================================================
    // Payment plans for yearly-amount lists (owner, 2026-12-07)
    // =====================================================================

    /** One fee's part this month: the share of its yearly amount and of its yearly discount. */
    private record PlanLine(FeeHead head, BigDecimal amount, BigDecimal discount) {
    }

    /**
     * What a student's plan bills this month: the lines, the term date when a term part is due, and a plain note
     * when the student joined mid-year ("Billed from December: 4 of 10 months").
     */
    private record PlanBill(List<PlanLine> lines, List<FeeStructureItem> items, LocalDate dueDate, String note) {
        static final PlanBill NONE = new PlanBill(List.of(), List.of(), null, null);
    }

    private static boolean isYearly(List<FeeStructureItem> items) {
        return !items.isEmpty() && items.get(0).getFeeStructure().isAmountsYearly();
    }

    /** The items a plan splits: every item this student is billed, except the one-time ones. */
    private static List<FeeStructureItem> splitItems(List<FeeStructureItem> items, Long studentId, Set<String> taking) {
        return items.stream()
                .filter(item -> billedTo(item, studentId, taking))
                .filter(item -> item.getFrequency() != FeeFrequency.ONE_TIME)
                .toList();
    }

    /** The plans these students chose, with an own plan's parts; a student missing is on the school's default. */
    private Map<Long, StudentFeePlan> plansOf(List<Long> studentIds, AcademicSession session) {
        Map<Long, StudentFeePlan> plans = new HashMap<>();
        if (!studentIds.isEmpty()) {
            studentPlans.findForStudents(studentIds, session.getId())
                    .forEach(plan -> plans.put(plan.getStudent().getId(), plan));
        }
        return plans;
    }

    /**
     * The parts of the year a student's plan bills in {@code period}.
     *
     * <p>Each fee's yearly amount and its yearly discount (applied before splitting) are split into the plan's
     * parts, the leftover paisa in the last, so a full year's parts add up to exactly the year. A student who
     * joined mid-year (by admission date) pays only for the months left (owner's option b): Monthly and Two terms
     * skip the parts due before they joined; Yearly bills, in the month they joined, the share of the months left.
     */
    private PlanBill planBill(Student student, AcademicSession session, YearMonth period, List<FeeStructureItem> items,
                              List<StudentConcession> concessions, LocalDate on, FeeSettings settings,
                              StudentFeePlan chosen) {
        if (items.isEmpty()) {
            return PlanBill.NONE;
        }
        FeePlan plan = chosen == null ? settings.getDefaultPlan() : chosen.getPlan();
        if (plan == FeePlan.OWN && !chosen.getParts().isEmpty()) {
            return ownBill(student, session, period, items, concessions, on, settings, chosen.getParts());
        }
        YearMonth first = YearMonth.from(session.getStartDate());
        YearMonth joined = student.getAdmissionDate() == null ? first : YearMonth.from(student.getAdmissionDate());
        if (joined.isBefore(first)) {
            joined = first;
        }
        int months = settings.getBillingMonths();
        FeePlan effective = plan == FeePlan.OWN ? FeePlan.MONTHLY : plan;
        if (effective == FeePlan.TWO_TERMS && (settings.getTerm1Due() == null || settings.getTerm2Due() == null)) {
            effective = FeePlan.MONTHLY;
        }
        List<YearMonth> monthly = FeePlanSplit.months(FeePlan.MONTHLY, first, months, null, null);
        List<YearMonth> partMonths = effective == FeePlan.TWO_TERMS
                ? List.of(YearMonth.from(settings.getTerm1Due()), YearMonth.from(settings.getTerm2Due()))
                : FeePlanSplit.months(effective == FeePlan.YEARLY ? FeePlan.YEARLY : FeePlan.MONTHLY, first, months, null, null);
        final YearMonth from = joined;
        // Two terms, joined after the last term date (owner, 2026-12-11, "ok a"): no term is left, so the months-left
        // share is billed in the month they joined, as Yearly does, instead of nothing at all.
        boolean noTermLeft = effective == FeePlan.TWO_TERMS && partMonths.stream().allMatch(m -> m.isBefore(from));

        List<PlanLine> lines = new ArrayList<>();
        List<FeeStructureItem> billed = new ArrayList<>();
        for (FeeStructureItem item : items) {
            BigDecimal gross = item.getAmount();
            BigDecimal off = discountFor(concessions, item.getFeeHead(), gross, on);
            BigDecimal amount;
            BigDecimal discount;
            if (effective == FeePlan.YEARLY || noTermLeft) {
                // Whole year in the first month; joined later: the months-left share, in the month they joined.
                YearMonth billMonth = from.isAfter(first) ? from : first;
                if (!period.equals(billMonth)) {
                    continue;
                }
                BigDecimal[] share = monthsLeftShare(gross, off, monthly, from);
                amount = share[0];
                discount = share[1];
            } else {
                List<BigDecimal> g = FeePlanSplit.split(gross, partMonths.size());
                List<BigDecimal> d = splitDiscount(g, off);
                amount = BigDecimal.ZERO;
                discount = BigDecimal.ZERO;
                for (int i = 0; i < partMonths.size(); i++) {
                    if (partMonths.get(i).equals(period) && !partMonths.get(i).isBefore(from)) {
                        amount = amount.add(g.get(i));
                        discount = discount.add(d.get(i));
                    }
                }
            }
            if (amount.signum() > 0) {
                lines.add(new PlanLine(item.getFeeHead(), amount, discount));
                billed.add(item);
            }
        }

        LocalDate dueDate = null;
        if (effective == FeePlan.TWO_TERMS && !noTermLeft && !lines.isEmpty()) {
            dueDate = YearMonth.from(settings.getTerm1Due()).equals(period) ? settings.getTerm1Due() : settings.getTerm2Due();
            if (dueDate.isBefore(on)) {
                dueDate = on;
            }
        }
        String note = null;
        if (from.isAfter(first)) {
            long left = monthly.stream().filter(m -> !m.isBefore(from)).count();
            long termsLeft = partMonths.stream().filter(m -> !m.isBefore(from)).count();
            note = effective == FeePlan.TWO_TERMS
                    ? "Billed from %s: %s".formatted(monthName(from),
                            termsLeft == 2 ? "both terms" : termsLeft == 1 ? "Term 2 only"
                                    : "no term left, so %d of %d months now".formatted(left, months))
                    : "Billed from %s: %d of %d months".formatted(monthName(from), left, months);
        }
        return new PlanBill(lines, billed, dueDate, note);
    }

    /** An item's amount and discount for the months from {@code from}: the whole year when joined at the start. */
    private static BigDecimal[] monthsLeftShare(BigDecimal gross, BigDecimal off, List<YearMonth> monthly, YearMonth from) {
        List<BigDecimal> g = FeePlanSplit.split(gross, monthly.size());
        List<BigDecimal> d = splitDiscount(g, off);
        BigDecimal amount = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        for (int i = 0; i < monthly.size(); i++) {
            if (!monthly.get(i).isBefore(from)) {
                amount = amount.add(g.get(i));
                discount = discount.add(d.get(i));
            }
        }
        return new BigDecimal[] {amount, discount};
    }

    /** The month a student's plan starts: the school year's first month, or the month they were admitted if later. */
    private static YearMonth joinedMonth(Student student, AcademicSession session) {
        YearMonth first = YearMonth.from(session.getStartDate());
        YearMonth joined = student.getAdmissionDate() == null ? first : YearMonth.from(student.getAdmissionDate());
        return joined.isBefore(first) ? first : joined;
    }

    /**
     * An own plan (owner, 2026-12-07, step 6): the family pays the year (the months-left share for a mid-year
     * joiner) in the parts typed for them. The year is laid out fee by fee, paisa by paisa, and each part takes
     * its run of it, so every part is exactly its typed amount and every fee exactly its year. A fee's discount
     * shows on the first part that bills it.
     */
    private PlanBill ownBill(Student student, AcademicSession session, YearMonth period, List<FeeStructureItem> items,
                             List<StudentConcession> concessions, LocalDate on, FeeSettings settings,
                             List<StudentFeePlanPart> parts) {
        List<YearMonth> monthly = FeePlanSplit.months(FeePlan.MONTHLY, YearMonth.from(session.getStartDate()),
                settings.getBillingMonths(), null, null);
        YearMonth from = joinedMonth(student, session);
        List<BigDecimal> nets = new ArrayList<>();
        List<BigDecimal> offs = new ArrayList<>();
        for (FeeStructureItem item : items) {
            BigDecimal[] share = monthsLeftShare(item.getAmount(),
                    discountFor(concessions, item.getFeeHead(), item.getAmount(), on), monthly, from);
            nets.add(share[0].subtract(share[1]));
            offs.add(share[1]);
        }
        List<PlanLine> lines = new ArrayList<>();
        List<FeeStructureItem> billed = new ArrayList<>();
        LocalDate dueDate = null;
        int partNo = 0;
        BigDecimal partStart = BigDecimal.ZERO;
        for (StudentFeePlanPart part : parts) {
            BigDecimal partEnd = partStart.add(part.getAmount());
            if (YearMonth.from(part.getDueDate()).equals(period)) {
                partNo = part.getPartNo();
                dueDate = part.getDueDate().isBefore(on) ? on : part.getDueDate();
                BigDecimal itemStart = BigDecimal.ZERO;
                for (int i = 0; i < items.size(); i++) {
                    BigDecimal itemEnd = itemStart.add(nets.get(i));
                    BigDecimal net = itemEnd.min(partEnd).subtract(itemStart.max(partStart)).max(BigDecimal.ZERO);
                    // The fee's discount on the part that bills its first paisa.
                    boolean firstOfItem = net.signum() > 0 && itemStart.compareTo(partStart) >= 0;
                    BigDecimal discount = firstOfItem ? offs.get(i) : BigDecimal.ZERO;
                    if (net.signum() > 0) {
                        lines.add(new PlanLine(items.get(i).getFeeHead(), net.add(discount), discount));
                        billed.add(items.get(i));
                    }
                    itemStart = itemEnd;
                }
            }
            partStart = partEnd;
        }
        String note = lines.isEmpty() ? null : "Own plan: part %d of %d".formatted(partNo, parts.size());
        return new PlanBill(lines, billed, dueDate, note);
    }

    /**
     * The year a family pays on a yearly-amount list (owner, 2026-12-07): the total after discounts (the
     * months-left share for a mid-year joiner), which an own plan's parts must add up to exactly. Null when the
     * student's class fees are not yearly.
     */
    @Transactional(readOnly = true)
    public BigDecimal yearToPay(UUID studentId) {
        YearShare share = yearShare(studentId);
        return share == null ? null : share.toPay();
    }

    /**
     * How the year to pay is made up (owner, 2026-12-11: "₹25,000 set, why ₹8,333?"): the year's fees, the months
     * left for a mid-year joiner and their amount, the discount on them, and the total. Null when not yearly.
     *
     * @param yearFees      the class's yearly amounts, the whole year, before any discount
     * @param monthsAmount  the share for the months left (all of yearFees when joined in the first month)
     * @param discount      the discount on those months
     * @param toPay         monthsAmount less discount: what an own plan's parts add up to
     */
    public record YearShare(BigDecimal yearFees, BigDecimal monthsAmount, BigDecimal discount, BigDecimal toPay,
                            YearMonth from, YearMonth to, int monthsLeft, int monthsInYear) {
    }

    /**
     * The family's fee picture for Fee collection (owner, 2026-12-26): plan, the year's totals when the class fees
     * are yearly amounts, what this year's bills came to, what is paid and what is owed now.
     */
    @Transactional(readOnly = true)
    public com.schoolmanagement.finance.dto.StudentFeeSummary feeSummary(UUID studentId) {
        AcademicSession session = academics.requireCurrentSession();
        Student student = studentRepository.findByUuid(studentId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        List<Invoice> thisYear = invoiceRepository.findForStudent(student.getId()).stream()
                .filter(i -> !i.isVoided() && i.getSession().getId().equals(session.getId()))
                .toList();
        BigDecimal billed = thisYear.stream().map(Invoice::getNetAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal paid = thisYear.stream().map(Invoice::getPaidAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Invoice> open = invoiceRepository.findOutstandingForStudent(student.getId());
        BigDecimal owed = open.stream().map(Invoice::getBalanceAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        YearShare share = yearShare(studentId);
        FeePlan own = studentPlans.findByStudentIdAndSessionId(student.getId(), session.getId())
                .map(StudentFeePlan::getPlan).orElse(null);
        FeeSettings settings = feeSettings.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new);
        FeePlan fallback = settings.getDefaultPlan();
        // This term ends the month before Term 2 falls due, while Term 2 is still ahead (owner, 2026-12-26).
        LocalDate term2 = settings.getTerm2Due();
        String termEnd = term2 != null && clock.today().isBefore(term2)
                ? YearMonth.from(term2).minusMonths(1).toString() : null;
        return new com.schoolmanagement.finance.dto.StudentFeeSummary(
                share != null, own, fallback,
                share == null ? null : Money.format(share.toPay()),
                Money.format(billed), Money.format(paid),
                share == null ? null : Money.format(share.toPay().subtract(paid).max(BigDecimal.ZERO)),
                Money.format(owed),
                open.isEmpty() ? null : open.get(0).getDueDate(),
                session.getName(), termEnd, YearMonth.from(session.getEndDate()).toString());
    }

    @Transactional(readOnly = true)
    public YearShare yearShare(UUID studentId) {
        AcademicSession session = academics.requireCurrentSession();
        Student student = studentRepository.findByUuid(studentId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        Enrollment enrollment = enrollmentRepository.findByStudentIdAndSessionId(student.getId(), session.getId())
                .orElse(null);
        if (enrollment == null) {
            return null;
        }
        List<FeeStructureItem> items = loadStructureItems(List.of(enrollment), session).get(scopeKey(enrollment));
        if (items == null || !isYearly(items)) {
            return null;
        }
        FeeSettings settings = feeSettings.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new);
        List<YearMonth> monthly = FeePlanSplit.months(FeePlan.MONTHLY, YearMonth.from(session.getStartDate()),
                settings.getBillingMonths(), null, null);
        YearMonth from = joinedMonth(student, session);
        List<StudentConcession> concessions = concessionRepository.findForStudents(List.of(student.getId()), session.getId());
        BigDecimal yearFees = BigDecimal.ZERO;
        BigDecimal monthsAmount = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        for (FeeStructureItem item : splitItems(items, student.getId(), optionalChoices(List.of(student.getId()), session))) {
            BigDecimal[] share = monthsLeftShare(item.getAmount(),
                    discountFor(concessions, item.getFeeHead(), item.getAmount(), clock.today()), monthly, from);
            yearFees = yearFees.add(item.getAmount());
            monthsAmount = monthsAmount.add(share[0]);
            discount = discount.add(share[1]);
        }
        int left = (int) monthly.stream().filter(month -> !month.isBefore(from)).count();
        YearMonth start = monthly.stream().filter(month -> !month.isBefore(from)).findFirst().orElse(from);
        return new YearShare(yearFees, monthsAmount, discount, monthsAmount.subtract(discount),
                start, monthly.get(monthly.size() - 1), left, monthly.size());
    }

    /** Whether the student has any fee bill this school year, a cancelled one aside: then the plan is settled. */
    @Transactional(readOnly = true)
    public boolean billedThisYear(Long studentId, Long sessionId) {
        return invoiceRepository.findForStudent(studentId).stream()
                .anyMatch(invoice -> invoice.getSession().getId().equals(sessionId) && !invoice.isVoided());
    }

    /**
     * The yearly discount spread over the parts, each part's discount never more than that part's amount and
     * the whole exactly the discount: split like the amount, then any excess carried on, then back.
     */
    static List<BigDecimal> splitDiscount(List<BigDecimal> parts, BigDecimal discount) {
        List<BigDecimal> d = new ArrayList<>(FeePlanSplit.split(discount, parts.size()));
        BigDecimal carry = BigDecimal.ZERO;
        for (int i = 0; i < d.size(); i++) {
            BigDecimal want = d.get(i).add(carry);
            BigDecimal take = want.min(parts.get(i));
            d.set(i, take);
            carry = want.subtract(take);
        }
        for (int i = d.size() - 1; i >= 0 && carry.signum() > 0; i--) {
            BigDecimal room = parts.get(i).subtract(d.get(i));
            BigDecimal take = carry.min(room);
            d.set(i, d.get(i).add(take));
            carry = carry.subtract(take);
        }
        return d;
    }

    private static String monthName(YearMonth month) {
        return month.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH);
    }

    /**
     * The total discount on one line.
     *
     * <p>Concessions stack, but the result is clamped to the line amount so a
     * generous set of discounts can never produce a negative charge -- the
     * CHECK constraint would reject the whole invoice, failing a run for
     * hundreds of students because of one student's configuration.
     */
    private BigDecimal discountFor(List<StudentConcession> concessions, FeeHead head,
                                   BigDecimal amount, LocalDate on) {
        BigDecimal total = BigDecimal.ZERO;

        for (StudentConcession concession : concessions) {
            if (!concession.isActiveOn(on) || !concession.appliesTo(head)) {
                continue;
            }
            total = total.add(concession.discountOn(amount));
        }
        return total.min(amount);
    }

    // =====================================================================
    // A just-admitted student's first bill (owner, 2026-12-07)
    // =====================================================================

    /**
     * What the student's first bill would hold this month, or the bill already made. Read only.
     */
    @Transactional(readOnly = true)
    public FirstBillPreview firstBillPreview(UUID studentId) {
        FirstBill plan = planFirstBill(studentId);
        LocalDate today = clock.today();
        List<FirstBillPreview.Line> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal discount = BigDecimal.ZERO;
        for (FeeStructureItem item : plan.due()) {
            BigDecimal amount = item.getAmount();
            BigDecimal off = discountFor(plan.concessions(), item.getFeeHead(), amount, today);
            total = total.add(amount);
            discount = discount.add(off);
            lines.add(new FirstBillPreview.Line(item.getFeeHead().getUuid(),
                    item.getFeeHead().getName(), Money.format(amount), Money.format(off),
                    Money.format(amount.subtract(off)), oneTimeOnFirstBill(item)));
        }
        for (PlanLine line : plan.planBill().lines()) {
            total = total.add(line.amount());
            discount = discount.add(line.discount());
            lines.add(new FirstBillPreview.Line(line.head().getUuid(), line.head().getName(), Money.format(line.amount()),
                    Money.format(line.discount()), Money.format(line.amount().subtract(line.discount())), false));
        }
        InvoiceSummary existing = plan.existing() == null ? null : toSummary(plan.existing());
        return new FirstBillPreview(plan.period().toString(),
                plan.enrollment().getSchoolClass().getName(), lines, Money.format(total), Money.format(discount),
                Money.format(total.subtract(discount)), existing, plan.planBill().note());
    }

    /**
     * Makes the student's first bill for this month from their class's fee list, with their discounts.
     *
     * <p>Unlike the monthly run, one-time and annual items are included even mid-year: this is the
     * student's first bill of the session, so an admission fee is not missed. Never twice: a student
     * already billed for this month is refused (the database also holds one bill per student per month),
     * and the monthly run later skips them for this month as it skips anyone already billed.
     */
    @Transactional
    public InvoiceResponse billFirst(UUID studentId) {
        FirstBill plan = planFirstBill(studentId);
        if (plan.existing() != null) {
            throw new BusinessRuleException("%s already has a fee bill for %s (%s)."
                    .formatted(plan.enrollment().getStudent().fullName(), plan.period(),
                            plan.existing().getInvoiceNumber()));
        }
        if (plan.due().isEmpty() && plan.planBill().lines().isEmpty()) {
            throw new BusinessRuleException("Nothing on the fee list of %s is due this month."
                    .formatted(plan.enrollment().getSchoolClass().getName()));
        }
        LocalDate today = clock.today();
        GenerateInvoicesRequest request = new GenerateInvoicesRequest(plan.period().toString(), today, null, null);
        Invoice invoice = invoiceRepository.save(buildInvoice(plan.enrollment().getStudent(), plan.enrollment(),
                plan.session(), request, plan.period(), plan.due(), plan.concessions(), plan.planBill()));
        log.info("First bill {} made for student {}", invoice.getInvoiceNumber(), plan.enrollment().getStudent().getId());
        events.publishEvent(new SystemEvents.InvoicesGenerated(plan.session().getSchoolId(), 1,
                plan.period().toString(), List.of(plan.enrollment().getStudent().getId())));
        return toResponse(invoice);
    }

    private record FirstBill(AcademicSession session, Enrollment enrollment, YearMonth period,
                             List<FeeStructureItem> due, List<StudentConcession> concessions, Invoice existing,
                             PlanBill planBill) {
    }

    /** Shared by the preview and the bill, so what is shown is exactly what is made. */
    private FirstBill planFirstBill(UUID studentId) {
        AcademicSession session = academics.requireCurrentSession();
        // Found through the school wall and the campus limit, as every student lookup is.
        Student student = studentRepository.findByUuid(studentId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));
        Enrollment enrollment = enrollmentRepository.findByStudentIdAndSessionId(student.getId(), session.getId())
                .orElseThrow(() -> new BusinessRuleException(
                        "%s is not in a class this school year yet. Place them in a section first."
                                .formatted(student.fullName())));

        YearMonth period = YearMonth.from(clock.today());
        YearMonth first = YearMonth.from(session.getStartDate());
        if (period.isBefore(first)) {
            period = first;
        }
        if (period.isAfter(YearMonth.from(session.getEndDate()))) {
            throw new BusinessRuleException("This school year has ended; there is no month left to bill.");
        }

        List<FeeStructureItem> items = loadStructureItems(List.of(enrollment), session).get(scopeKey(enrollment));
        if (items == null || items.isEmpty()) {
            throw new BusinessRuleException("%s has no fee list this school year. Set one up in Fee setup."
                    .formatted(enrollment.getSchoolClass().getName()));
        }

        List<Invoice> earlier = invoiceRepository.findForStudent(student.getId()).stream()
                .filter(invoice -> invoice.getSession().getId().equals(session.getId()))
                .toList();
        String billingPeriod = period.toString();
        Invoice existing = earlier.stream()
                .filter(invoice -> invoice.getBillingPeriod().equals(billingPeriod))
                .findFirst().orElse(null);
        boolean firstOfSession = earlier.isEmpty();
        int monthIndex = monthIndexWithinSession(session, period);
        Set<String> taking = optionalChoices(List.of(student.getId()), session);
        boolean yearly = isYearly(items);
        List<FeeStructureItem> due = items.stream()
                .filter(item -> billedTo(item, student.getId(), taking))
                // A yearly-amount list: its one-time items as before; the rest by the student's plan, below.
                .filter(item -> !yearly || item.getFrequency() == FeeFrequency.ONE_TIME)
                .filter(item -> item.getFrequency().billableInMonth(monthIndex)
                        || (firstOfSession && oneTimeOnFirstBill(item)))
                .toList();

        List<StudentConcession> concessions = concessionRepository
                .findForStudents(List.of(student.getId()), session.getId());
        PlanBill planBill = PlanBill.NONE;
        if (yearly) {
            FeeSettings plans = feeSettings.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new);
            planBill = planBill(student, session, period, splitItems(items, student.getId(), taking), concessions,
                    clock.today(), plans, plansOf(List.of(student.getId()), session).get(student.getId()));
        }
        return new FirstBill(session, enrollment, period, due, concessions, existing, planBill);
    }

    /**
     * Whether a class fee item is billed to this student: every item the whole class pays, and an optional one
     * (transport, a trip) only when the student takes it (owner, 2026-12-07).
     */
    private static boolean billedTo(FeeStructureItem item, Long studentId, Set<String> taking) {
        return item.getFeeHead().getHeadType().isAutomaticallyBilled()
                || taking.contains(studentId + ":" + item.getFeeHead().getId());
    }

    /** "studentId:feeHeadId" for every optional fee these students take this school year. */
    private Set<String> optionalChoices(List<Long> studentIds, AcademicSession session) {
        Set<String> taking = new HashSet<>();
        if (!studentIds.isEmpty()) {
            optionalFees.findForStudents(studentIds, session.getId())
                    .forEach(choice -> taking.add(choice.getStudent().getId() + ":" + choice.getFeeHead().getId()));
        }
        return taking;
    }

    /** One-time and annual items: billed once, on the session's first month or a new student's first bill. */
    private static boolean oneTimeOnFirstBill(FeeStructureItem item) {
        return item.getFrequency() == FeeFrequency.ONE_TIME || item.getFrequency() == FeeFrequency.ANNUAL;
    }

    private List<Enrollment> resolveCohort(GenerateInvoicesRequest request,
                                           AcademicSession session) {
        if (request.sectionId() != null) {
            Section section = academics.findSection(request.sectionId());
            return enrollmentRepository.findEnrolledInSection(section.getId(), session.getId());
        }

        List<Enrollment> all = enrollmentRepository.findEnrolledInSession(session.getId());

        if (request.classId() != null) {
            var schoolClass = academics.findClass(request.classId());
            return all.stream()
                    .filter(e -> e.getSchoolClass().getId().equals(schoolClass.getId()))
                    .toList();
        }
        return all;
    }

    private Map<Long, List<StudentConcession>> loadConcessions(List<Enrollment> cohort,
                                                               AcademicSession session) {
        List<Long> studentIds = cohort.stream().map(e -> e.getStudent().getId()).toList();

        Map<Long, List<StudentConcession>> byStudent = new HashMap<>();
        concessionRepository.findForStudents(studentIds, session.getId())
                .forEach(concession -> byStudent
                        .computeIfAbsent(concession.getStudent().getId(), k -> new ArrayList<>())
                        .add(concession));

        return byStudent;
    }

    /**
     * Structure items keyed by class+campus, loaded once for the whole run.
     *
     * <p>A generation run for 800 students touches at most a dozen structures.
     * Resolving them per student would be the N+1 that turns a monthly run
     * into a timeout.
     */
    private Map<String, List<FeeStructureItem>> loadStructureItems(List<Enrollment> cohort,
                                                                   AcademicSession session) {
        Map<String, FeeStructure> structureByScope = new HashMap<>();

        for (Enrollment enrollment : cohort) {
            String key = scopeKey(enrollment);
            if (structureByScope.containsKey(key)) {
                continue;
            }

            Long campusId = enrollment.getStudent().getCampus() == null
                    ? null
                    : enrollment.getStudent().getCampus().getId();

            List<FeeStructure> applicable = campusId == null
                    ? structureRepository.findSchoolWide(
                            session.getId(), enrollment.getSchoolClass().getId())
                    : structureRepository.findApplicable(
                            session.getId(), enrollment.getSchoolClass().getId(), campusId);

            // Ordered campus-specific first by the query, so the narrower rule
            // wins when a school prices one campus differently.
            applicable.stream().findFirst()
                    .ifPresent(structure -> structureByScope.put(key, structure));
        }

        if (structureByScope.isEmpty()) {
            return Map.of();
        }

        List<Long> structureIds = structureByScope.values().stream()
                .map(FeeStructure::getId)
                .distinct()
                .toList();

        Map<Long, List<FeeStructureItem>> itemsByStructure = new HashMap<>();
        structureRepository.findItemsForStructures(structureIds)
                .forEach(item -> itemsByStructure
                        .computeIfAbsent(item.getFeeStructure().getId(), k -> new ArrayList<>())
                        .add(item));

        Map<String, List<FeeStructureItem>> byScope = new HashMap<>();
        structureByScope.forEach((key, structure) ->
                byScope.put(key, itemsByStructure.getOrDefault(structure.getId(), List.of())));

        return byScope;
    }

    private String scopeKey(Enrollment enrollment) {
        Long campusId = enrollment.getStudent().getCampus() == null
                ? null
                : enrollment.getStudent().getCampus().getId();
        return enrollment.getSchoolClass().getId() + ":" + campusId;
    }

    /**
     * How many months into the session this period falls.
     *
     * <p>Quarterly items bill in months 0, 3, 6, 9 <em>of the session</em>, not
     * of the calendar year: a session starting in April has its first quarter
     * in April, and calendar quarters would bill it in the wrong months.
     */
    private int monthIndexWithinSession(AcademicSession session, YearMonth period) {
        YearMonth start = YearMonth.from(session.getStartDate());
        long months = java.time.temporal.ChronoUnit.MONTHS.between(start, period);
        return (int) Math.max(0, months);
    }

    private YearMonth parsePeriod(String billingPeriod) {
        try {
            return YearMonth.parse(billingPeriod);
        } catch (Exception exception) {
            throw new BusinessRuleException(
                    "Billing period must look like 2026-09");
        }
    }

    // =====================================================================
    // Reading
    // =====================================================================

    @Transactional(readOnly = true)
    public PageResponse<InvoiceSummary> list(Pageable pageable) {
        return list(ClassScope.ALL, null, pageable);
    }

    /**
     * Invoices newest first, narrowed by the shared filter bar and a status.
     *
     * <p>Campus is the student's; class and section are the student's current
     * enrolment (see {@link ClassScope}), so the list agrees with the student
     * list for the same choice.
     */
    @Transactional(readOnly = true)
    public PageResponse<InvoiceSummary> list(ClassScope scope, InvoiceStatus status, Pageable pageable) {
        Specification<Invoice> spec = (root, query, cb) -> {
            var student = root.get("student");
            return cb.and(java.util.stream.Stream.of(
                            scope.onCampus(student, cb),
                            scope.enrolledIn(student, query, cb),
                            status == null ? null : cb.equal(root.get("status"), status))
                    .filter(java.util.Objects::nonNull)
                    .toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("issueDate"), Sort.Order.desc("id")));
        Page<Invoice> page = invoiceRepository.findAll(spec, newestFirst);
        return PageResponse.from(page.map(InvoiceService::toSummary));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse get(UUID id) {
        Invoice invoice = invoiceRepository.findByUuidWithItems(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Fee bill", id));
        return toResponse(invoice);
    }

    @Transactional(readOnly = true)
    public List<InvoiceSummary> forStudent(UUID studentId) {
        Student student = studentRepository.findByUuid(studentId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId));

        return invoiceRepository.findForStudent(student.getId()).stream()
                .map(InvoiceService::toSummary)
                .toList();
    }

    // =====================================================================
    // Voiding
    // =====================================================================

    /**
     * Cancels an invoice. Never deletes it.
     *
     * <p>Refused once any money has been received against it: the payment
     * would be left allocated to a cancelled bill. The correct sequence is to
     * reverse the payment first, which is a deliberate, recorded act.
     */
    @Transactional
    public InvoiceResponse voidInvoice(UUID id, VoidInvoiceRequest request) {
        Invoice invoice = invoiceRepository.findByUuidWithItems(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Fee bill", id));

        if (invoice.isVoided()) {
            throw new BusinessRuleException("This fee bill is already void");
        }
        if (invoice.getPaidAmount().signum() != 0) {
            throw new BusinessRuleException(
                    "%s has payments totalling %s against it. Reverse those first."
                            .formatted(invoice.getInvoiceNumber(),
                                    Money.format(invoice.getPaidAmount())));
        }

        invoice.voidInvoice(request.reason());
        log.info("Voided invoice {} ({})", invoice.getInvoiceNumber(), request.reason());

        return toResponse(invoiceRepository.save(invoice));
    }

    /**
     * Applies the late-fee rule, then moves past-due invoices to OVERDUE, as
     * of today at the school.
     *
     * <p>Run nightly by {@link LateFeeJob} and on demand from the invoices
     * screen. Both steps are idempotent, so running it twice changes nothing.
     */
    @Transactional
    public int refreshOverdueStatuses() {
        return refreshOverdueStatuses(clock.today());
    }

    /** The same, as of a given date: the job's and the tests' entry point. */
    @Transactional
    public int refreshOverdueStatuses(LocalDate today) {
        lateFees.apply(today);
        List<Invoice> stale = invoiceRepository.findOverdueAsOf(today);

        int updated = 0;
        for (Invoice invoice : stale) {
            if (invoice.markOverdueIfPast(today)) {
                invoiceRepository.save(invoice);
                updated++;
            }
        }
        return updated;
    }

    // =====================================================================
    // Mapping
    // =====================================================================

    static InvoiceSummary toSummary(Invoice invoice) {
        return new InvoiceSummary(
                invoice.getUuid(), invoice.getInvoiceNumber(),
                invoice.getStudent().getUuid(), invoice.getStudent().fullName(),
                invoice.getStudent().getAdmissionNumber(),
                invoice.getBillingPeriod(), invoice.getDueDate(),
                Money.format(invoice.getDiscountAmount()),
                Money.format(invoice.getFineAmount()),
                Money.format(invoice.getNetAmount()),
                Money.format(invoice.getPaidAmount()),
                Money.format(invoice.getBalanceAmount()),
                invoice.getStatus(), invoice.isFineWaived());
    }

    static InvoiceResponse toResponse(Invoice invoice) {
        List<InvoiceItemResponse> items = invoice.getItems().stream()
                .map(item -> new InvoiceItemResponse(
                        item.getUuid(), item.getDescription(),
                        Money.format(item.getAmount()),
                        Money.format(item.getDiscountAmount()),
                        Money.format(item.getNetAmount())))
                .toList();

        return new InvoiceResponse(
                invoice.getUuid(), invoice.getInvoiceNumber(),
                invoice.getStudent().getUuid(), invoice.getStudent().fullName(),
                invoice.getStudent().getAdmissionNumber(),
                invoice.getSchoolClass() == null ? null : invoice.getSchoolClass().getName(),
                invoice.getBillingPeriod(), invoice.getIssueDate(), invoice.getDueDate(),
                Money.format(invoice.getGrossAmount()),
                Money.format(invoice.getDiscountAmount()),
                Money.format(invoice.getFineAmount()),
                Money.format(invoice.getNetAmount()),
                Money.format(invoice.getPaidAmount()),
                Money.format(invoice.getBalanceAmount()),
                invoice.getStatus(), invoice.getVoidReason(),
                invoice.isFineWaived(), invoice.getFineWaiveReason(), items);
    }
}
