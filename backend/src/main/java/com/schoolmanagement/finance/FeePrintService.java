package com.schoolmanagement.finance;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.dto.Letterhead;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.ReceiptPrint;
import com.schoolmanagement.finance.dto.VoucherSheet;
import com.schoolmanagement.people.enrollment.ClassScope;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What a printed receipt and a printed fee voucher show.
 *
 * <p>The server assembles the facts -- the letterhead, the class and roll
 * number, the amount in words, the late amount -- and the browser lays them
 * out and prints. The late amount comes from {@link LateFeeRule}, the same
 * arithmetic the nightly run uses, so the voucher's promise and the fine a
 * parent is later charged cannot disagree.
 */
@Service
public class FeePrintService {

    /** A guard against a runaway print, not a business rule. */
    static final int MAX_VOUCHERS = 1000;

    private static final List<InvoiceStatus> UNPAID =
            List.of(InvoiceStatus.ISSUED, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE);

    private final PaymentService payments;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StudentConcessionRepository concessionRepository;
    private final SchoolRepository schoolRepository;
    private final LateFeeService lateFees;
    private final SchoolClock clock;
    private final com.schoolmanagement.people.guardian.StudentGuardianRepository guardians;
    private final StudentFeePlanRepository studentPlans;
    private final InvoiceService invoices;

    public FeePrintService(PaymentService payments,
                           InvoiceRepository invoiceRepository,
                           PaymentRepository paymentRepository,
                           EnrollmentRepository enrollmentRepository,
                           StudentConcessionRepository concessionRepository,
                           SchoolRepository schoolRepository,
                           LateFeeService lateFees,
                           SchoolClock clock,
                           com.schoolmanagement.people.guardian.StudentGuardianRepository guardians,
                           StudentFeePlanRepository studentPlans,
                           InvoiceService invoices) {
        this.payments = payments;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.concessionRepository = concessionRepository;
        this.schoolRepository = schoolRepository;
        this.lateFees = lateFees;
        this.clock = clock;
        this.guardians = guardians;
        this.studentPlans = studentPlans;
        this.invoices = invoices;
    }

    // =====================================================================
    // Receipt
    // =====================================================================

    @Transactional(readOnly = true)
    public ReceiptPrint receipt(UUID paymentId) {
        Payment payment = paymentRepository.findByUuidWithAllocations(paymentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Payment", paymentId));
        PaymentResponse response = payments.get(paymentId);
        School school = currentSchool();

        Enrollment enrollment = currentEnrollments(List.of(payment.getStudent().getId()))
                .get(payment.getStudent().getId());

        // A receipt with all the information (owner, 2026-12-11): the parent, the school year, each fee by name,
        // what is still owed and what falls due next.
        Long studentId = payment.getStudent().getId();
        var parent = guardians.findByStudentId(studentId).stream()
                .sorted(Comparator.comparing((com.schoolmanagement.people.guardian.StudentGuardian g) -> !g.isPrimary()))
                .findFirst().orElse(null);
        List<Long> billIds = payment.getAllocations().stream().map(a -> a.getInvoice().getId()).distinct().toList();
        Map<Long, Invoice> withItems = billIds.isEmpty() ? Map.of()
                : invoiceRepository.findWithItemsByIdIn(billIds).stream().collect(Collectors.toMap(Invoice::getId, Function.identity()));
        List<ReceiptPrint.Bill> bills = billIds.stream().map(withItems::get).filter(Objects::nonNull).map(FeePrintService::billLines).toList();
        List<Invoice> open = invoiceRepository.findOutstandingForStudent(studentId);
        BigDecimal owed = open.stream().map(Invoice::getBalanceAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        String nextAmount = null;
        LocalDate nextDate = null;
        String nextLabel = null;
        if (!open.isEmpty()) {
            Invoice first = open.get(0);
            nextAmount = Money.format(first.getBalanceAmount());
            nextDate = first.getDueDate();
            nextLabel = "Fee bill " + first.getInvoiceNumber();
        } else if (enrollment != null) {
            LocalDate today = clock.today();
            var part = studentPlans.findByStudentIdAndSessionId(studentId, enrollment.getSession().getId())
                    .filter(plan -> plan.getPlan() == FeePlan.OWN).stream()
                    .flatMap(plan -> plan.getParts().stream())
                    .filter(p -> p.getDueDate() != null && p.getDueDate().isAfter(today))
                    .min(Comparator.comparing(StudentFeePlanPart::getDueDate)).orElse(null);
            if (part != null) {
                nextAmount = Money.format(part.getAmount());
                nextDate = part.getDueDate();
                nextLabel = "Part " + part.getPartNo();
            }
        }

        // The year's totals (owner, 2026-12-11): what the year costs, what is paid so far, what remains. Months
        // not billed yet count, so "remaining" is honest before the later bills are made.
        String yearToPay = null;
        String paidThisYear = null;
        String remaining = null;
        InvoiceService.YearShare share = enrollment == null ? null : invoices.yearShare(payment.getStudent().getUuid());
        if (enrollment != null) {
            // Paid so far this year on every receipt, yearly class fees or not (owner, 2026-12-26).
            Long sessionId = enrollment.getSession().getId();
            BigDecimal paid = invoiceRepository.findForStudent(studentId).stream()
                    .filter(i -> !i.isVoided() && i.getSession().getId().equals(sessionId))
                    .map(Invoice::getPaidAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            paidThisYear = Money.format(paid);
            if (share != null) {
                yearToPay = Money.format(share.toPay());
                remaining = Money.format(share.toPay().subtract(paid).max(BigDecimal.ZERO));
            }
        }

        return new ReceiptPrint(
                letterhead(school), response,
                enrollment == null ? null : enrollment.getSchoolClass().getName(),
                enrollment == null ? null : enrollment.getSection().getName(),
                enrollment == null ? null : enrollment.getRollNumber(),
                inWords(school, payment.getAmount()),
                enrollment == null ? null : enrollment.getSession().getName(),
                parent == null ? null : parent.getGuardian().fullName(),
                parent == null ? null : parent.getRelationship().name(),
                parent == null ? null : parent.getGuardian().getPhone(),
                bills,
                Money.format(owed),
                nextAmount, nextDate, nextLabel,
                yearToPay, paidThisYear, remaining);
    }

    /** A bill's fees by name, then its discount and late fee, for the receipt. */
    private static ReceiptPrint.Bill billLines(Invoice invoice) {
        List<ReceiptPrint.Line> lines = new java.util.ArrayList<>();
        for (InvoiceItem item : invoice.getItems()) {
            String name = item.getDescription() != null && !item.getDescription().isBlank()
                    ? item.getDescription() : item.getFeeHead().getName();
            lines.add(new ReceiptPrint.Line(name, Money.format(item.getAmount())));
        }
        BigDecimal discount = invoice.getItems().stream().map(InvoiceItem::getDiscountAmount)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (discount.signum() > 0) {
            lines.add(new ReceiptPrint.Line("Discount", Money.format(discount.negate())));
        }
        if (invoice.getFineAmount() != null && invoice.getFineAmount().signum() > 0) {
            lines.add(new ReceiptPrint.Line("Late fee", Money.format(invoice.getFineAmount())));
        }
        return new ReceiptPrint.Bill(invoice.getInvoiceNumber(), invoice.getBillingPeriod(), lines);
    }

    // =====================================================================
    // Vouchers
    // =====================================================================

    @Transactional(readOnly = true)
    public VoucherSheet voucher(UUID invoiceId) {
        Invoice invoice = invoiceRepository.findByUuidWithItems(invoiceId)
                .orElseThrow(() -> ResourceNotFoundException.of("Fee bill", invoiceId));
        if (invoice.isVoided()) {
            throw new BusinessRuleException("A void fee bill cannot be printed as a voucher");
        }
        return sheet(List.of(invoice));
    }

    /**
     * Unpaid vouchers for one billing period, narrowed by campus, class or
     * section (current enrolment), in class, section and roll order -- the
     * order a class teacher hands them out in.
     */
    @Transactional(readOnly = true)
    public VoucherSheet vouchers(String billingPeriod, ClassScope scope) {
        if (billingPeriod == null || !billingPeriod.matches("\\d{4}-\\d{2}")) {
            throw new BusinessRuleException("Billing period must look like 2026-09");
        }
        Specification<Invoice> spec = (root, query, cb) -> {
            var student = root.get("student");
            return cb.and(java.util.stream.Stream.of(
                            cb.equal(root.get("billingPeriod"), billingPeriod),
                            root.get("status").in(UNPAID),
                            scope.onCampus(student, cb),
                            scope.enrolledIn(student, query, cb))
                    .filter(Objects::nonNull)
                    .toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        List<Long> ids = invoiceRepository.findAll(spec, Sort.by("id")).stream()
                .map(Invoice::getId).toList();
        if (ids.size() > MAX_VOUCHERS) {
            throw new BusinessRuleException(
                    "That is %d vouchers, more than the %d that can be printed at once. Print one class at a time."
                            .formatted(ids.size(), MAX_VOUCHERS));
        }
        return sheet(ids.isEmpty() ? List.of() : invoiceRepository.findWithItemsByIdIn(ids));
    }

    private VoucherSheet sheet(List<Invoice> invoices) {
        School school = currentSchool();
        FeeSettings settings = lateFees.settingsEntity();
        LateFeeRule rule = settings.lateFeeRule();
        LocalDate today = clock.today();
        Set<Long> exempt = new HashSet<>(concessionRepository.findLateFeeExemptStudentIds(today));

        Map<Long, Enrollment> enrollments = currentEnrollments(
                invoices.stream().map(i -> i.getStudent().getId()).distinct().toList());

        List<VoucherSheet.Voucher> vouchers = invoices.stream()
                .sorted(Comparator
                        .comparing((Invoice i) -> sortKey(enrollments.get(i.getStudent().getId())))
                        .thenComparing(i -> i.getStudent().fullName(), String.CASE_INSENSITIVE_ORDER))
                .map(invoice -> {
                    Enrollment enrollment = enrollments.get(invoice.getStudent().getId());
                    LocalDate lateFrom = null;
                    String afterDue = null;
                    // Only a promise about the future: an invoice already
                    // fined shows its fine in the totals instead.
                    boolean willBeFined = rule.isActive() && !invoice.isFineWaived()
                            && !exempt.contains(invoice.getStudent().getId())
                            && invoice.getFineAmount().signum() == 0
                            && !rule.firstLateDay(invoice.getDueDate()).isBefore(today);
                    if (willBeFined) {
                        lateFrom = rule.firstLateDay(invoice.getDueDate());
                        afterDue = Money.format(invoice.getBalanceAmount().add(rule.firstDayFine()));
                    }
                    return new VoucherSheet.Voucher(
                            InvoiceService.toResponse(invoice),
                            enrollment == null ? null : enrollment.getSection().getName(),
                            enrollment == null ? null : enrollment.getRollNumber(),
                            inWords(school, invoice.getBalanceAmount()),
                            lateFrom, afterDue);
                })
                .toList();

        return new VoucherSheet(
                letterhead(school),
                new VoucherSheet.BankDetails(settings.getBankName(), settings.getBankAccountName(),
                        settings.getBankAccountNumber(), settings.getBankIfsc(),
                        settings.getBankBranch(), settings.getUpiId()),
                new VoucherSheet.LateFeeTerms(rule.mode(), Money.format(rule.amount()),
                        rule.graceDays(), Money.formatNullable(rule.max())),
                settings.getVoucherNote(),
                vouchers);
    }

    /** Class level, class name, section, then roll number as a number where it is one. */
    private static String sortKey(Enrollment enrollment) {
        if (enrollment == null) {
            return "~";
        }
        String roll = enrollment.getRollNumber() == null ? "" : enrollment.getRollNumber();
        String paddedRoll = roll.matches("\\d{1,9}") ? "%09d".formatted(Integer.parseInt(roll)) : roll;
        // Padded, so Class 10 sorts after Class 9 rather than after Class 1.
        return "%04d|%s|%s|%s".formatted(enrollment.getSchoolClass().getNumericLevel() + 100,
                enrollment.getSchoolClass().getName(), enrollment.getSection().getName(), paddedRoll);
    }

    // =====================================================================
    // Shared
    // =====================================================================

    private Map<Long, Enrollment> currentEnrollments(List<Long> studentIds) {
        if (studentIds.isEmpty()) {
            return Map.of();
        }
        return enrollmentRepository.findCurrentForStudents(studentIds).stream()
                .collect(Collectors.toMap(e -> e.getStudent().getId(), Function.identity(), (a, b) -> a));
    }

    private School currentSchool() {
        Long schoolId = TenantContext.require();
        return schoolRepository.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
    }

    public static Letterhead letterhead(School school) {
        return new Letterhead(school.getName(), school.getAddress(), school.getCity(),
                school.getPhone(), school.getEmail(), school.getLogoUrl() != null,
                school.getCurrency(), school.getSettings().affiliationNumber(), school.getSettings().udiseCode(),
                Boolean.TRUE.equals(school.getSettings().printWatermark()));
    }

    /** Words are written in rupees, so a school billing in another currency gets none. */
    private static String inWords(School school, BigDecimal amount) {
        return "INR".equalsIgnoreCase(school.getCurrency()) ? IndianAmountWords.rupees(amount) : null;
    }
}
