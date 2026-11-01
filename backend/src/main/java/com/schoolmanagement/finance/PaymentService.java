package com.schoolmanagement.finance;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.numbering.NumberSequenceService;
import com.schoolmanagement.finance.dto.DailyCollectionSheet;
import com.schoolmanagement.finance.dto.PaymentAllocationRequest;
import com.schoolmanagement.finance.dto.PaymentAllocationResponse;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.finance.dto.ReversePaymentRequest;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.people.enrollment.ClassScope;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.UUID;

/**
 * Taking money and undoing it (FEE-8 .. FEE-12).
 *
 * <p>The most consequential write in the product. Three invariants hold, all
 * enforced inside a single transaction:
 *
 * <ol>
 *   <li><strong>Allocations sum to the payment.</strong> Money that arrives
 *       must be accounted for against invoices to the paisa. A payment whose
 *       parts do not add up is a ledger that will never reconcile.</li>
 *   <li><strong>No invoice is overpaid.</strong> Allocating more than an
 *       invoice's balance would push it negative, which the CHECK constraint
 *       rejects anyway -- better to refuse with an explanation than to fail
 *       the whole transaction on a constraint the clerk cannot interpret.</li>
 *   <li><strong>Nothing is ever deleted.</strong> A reversal (FEE-12) is a new
 *       row carrying the negative amount, with negative allocations that put
 *       the balances back. Both halves stay in the ledger, because the parent
 *       is holding a printed receipt and "why is this different?" must have an
 *       answer.</li>
 * </ol>
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final InvoiceRepository invoiceRepository;
    private final StudentRepository studentRepository;
    private final NumberSequenceService numbering;
    private final CurrentUser currentUser;
    private final UserRepository userRepository;
    private final SchoolClock clock;

    public PaymentService(PaymentRepository paymentRepository,
                          InvoiceRepository invoiceRepository,
                          StudentRepository studentRepository,
                          NumberSequenceService numbering,
                          CurrentUser currentUser,
                          UserRepository userRepository,
                          SchoolClock clock) {
        this.paymentRepository = paymentRepository;
        this.invoiceRepository = invoiceRepository;
        this.studentRepository = studentRepository;
        this.numbering = numbering;
        this.currentUser = currentUser;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    // =====================================================================
    // Recording (FEE-8, FEE-9, FEE-10)
    // =====================================================================

    @Transactional
    public PaymentResponse record(RecordPaymentRequest request) {
        return record(request, currentUser.id());
    }

    /**
     * A payment the gateway confirmed (STEP 2C-b): nobody at the school took
     * it, so it is credited to nobody -- shown as "Online" -- whoever happens
     * to be signed in when it is recorded, and it is never in anyone's cash.
     */
    @Transactional
    public PaymentResponse recordReceivedOnline(RecordPaymentRequest request) {
        if (request.method() != PaymentMethod.ONLINE) {
            throw new IllegalArgumentException("A gateway payment is recorded as Online");
        }
        return record(request, null);
    }

    private PaymentResponse record(RecordPaymentRequest request, Long receivedBy) {
        Student student = findStudent(request.studentId());
        BigDecimal amount = request.amount();
        // Before any balance is read: a payment for the same student at the
        // same moment waits here, then sees what this one leaves.
        invoiceRepository.lockForPayment(student.getId());

        if (amount.signum() <= 0) {
            throw new BusinessRuleException("A payment must be greater than zero");
        }
        if (request.method().requiresReference()
                && (request.referenceNumber() == null || request.referenceNumber().isBlank())) {
            // A cheque with no number cannot be reconciled against a bank
            // statement, which is the whole point of recording the method.
            throw new BusinessRuleException(
                    "A %s payment needs a reference number"
                            .formatted(request.method().name().toLowerCase().replace('_', ' ')));
        }

        // Today at the school, not on the server: at 00:30 in India the
        // server's UTC date is still yesterday.
        LocalDate today = clock.today();
        LocalDate paymentDate = request.paymentDate() == null ? today : request.paymentDate();

        if (paymentDate.isAfter(today)) {
            throw new BusinessRuleException("A payment cannot be dated in the future");
        }

        List<Allocation> allocations = request.allocations() == null || request.allocations().isEmpty()
                ? allocateOldestFirst(student, amount)
                : allocateExplicitly(student, amount, request.allocations());

        Payment payment = new Payment(
                student,
                numbering.next(NumberSequenceService.RECEIPT, "RCP"),
                amount, request.method(), paymentDate);

        payment.setReferenceNumber(request.referenceNumber());
        payment.setNotes(request.notes());
        payment.setReceivedBy(receivedBy);

        for (Allocation allocation : allocations) {
            allocation.invoice().applyPayment(allocation.amount());
            invoiceRepository.save(allocation.invoice());
            payment.addAllocation(new PaymentAllocation(allocation.invoice(), allocation.amount()));
        }

        Payment saved = paymentRepository.save(payment);
        log.info("Recorded payment {} of {} for student {} across {} invoice(s)",
                saved.getReceiptNumber(), amount.toPlainString(), student.getId(),
                allocations.size());

        return toResponse(saved);
    }

    /**
     * Settles the oldest outstanding invoices first.
     *
     * <p>What a clerk taking a round sum actually wants, and what a parent
     * expects: the oldest debt clears first. Any remainder is refused rather
     * than held as credit -- a parent wallet is FEE-17, deferred to v1.2, and
     * silently keeping unallocated money would be the worst possible stand-in
     * for it.
     */
    private List<Allocation> allocateOldestFirst(Student student, BigDecimal amount) {
        List<Invoice> outstanding = invoiceRepository.findOutstandingForStudent(student.getId());

        if (outstanding.isEmpty()) {
            throw new BusinessRuleException(
                    "%s has no outstanding fee bills to pay against."
                            .formatted(student.fullName()));
        }

        List<Allocation> allocations = new ArrayList<>();
        BigDecimal remaining = amount;

        for (Invoice invoice : outstanding) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal take = remaining.min(invoice.getBalanceAmount());
            if (take.signum() <= 0) {
                continue;
            }
            allocations.add(new Allocation(invoice, take));
            remaining = remaining.subtract(take);
        }

        if (remaining.signum() > 0) {
            BigDecimal totalDue = amount.subtract(remaining);
            throw new BusinessRuleException(
                    "%s owes %s but %s was offered. Collect the exact amount, or allocate explicitly."
                            .formatted(student.fullName(), Money.format(totalDue),
                                    Money.format(amount)));
        }
        return allocations;
    }

    /**
     * Applies allocations the caller specified.
     *
     * <p>The sum is checked against the payment before anything is written.
     * Accepting a mismatch would create money (or destroy it) inside the
     * ledger, and no report afterwards could tell you where it went.
     */
    private List<Allocation> allocateExplicitly(Student student, BigDecimal amount,
                                                List<PaymentAllocationRequest> requested) {
        List<Allocation> allocations = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;

        for (PaymentAllocationRequest line : requested) {
            if (!seen.add(line.invoiceId())) {
                throw new BusinessRuleException(
                        "The same fee bill appears twice in this payment");
            }

            Invoice invoice = invoiceRepository.findByUuid(line.invoiceId())
                    .orElseThrow(() -> ResourceNotFoundException.of("Fee bill", line.invoiceId()));

            // A payment for one student must not touch another's invoice, even
            // within the same school -- that would silently move money between
            // families.
            if (!invoice.getStudent().getId().equals(student.getId())) {
                throw new BusinessRuleException(
                        "Fee bill %s does not belong to %s"
                                .formatted(invoice.getInvoiceNumber(), student.fullName()));
            }
            if (!invoice.getStatus().acceptsPayment()) {
                throw new BusinessRuleException(
                        "Fee bill %s is %s and cannot take a payment"
                                .formatted(invoice.getInvoiceNumber(),
                                        invoice.getStatus().name().toLowerCase()));
            }
            if (line.amount().compareTo(invoice.getBalanceAmount()) > 0) {
                throw new BusinessRuleException(
                        "Fee bill %s has a balance of %s; %s was allocated to it"
                                .formatted(invoice.getInvoiceNumber(),
                                        Money.format(invoice.getBalanceAmount()),
                                        Money.format(line.amount())));
            }

            allocations.add(new Allocation(invoice, line.amount()));
            total = total.add(line.amount());
        }

        // compareTo, not equals: BigDecimal.equals("10.00", "10.0") is false
        // because it compares scale as well as value, and the two arrive with
        // different scales depending on how the client serialised them.
        if (total.compareTo(amount) != 0) {
            throw new BusinessRuleException(
                    "Allocations total %s but the payment is %s. They must match exactly."
                            .formatted(Money.format(total), Money.format(amount)));
        }
        return allocations;
    }

    // =====================================================================
    // Reversal (FEE-12)
    // =====================================================================

    /**
     * Undoes a payment with a compensating entry.
     *
     * <p>The original row is untouched. A new payment carries the negative
     * amount and mirror-image allocations, so every invoice balance returns to
     * what it was and both halves remain visible in the ledger.
     */
    @Transactional
    public PaymentResponse reverse(UUID paymentId, ReversePaymentRequest request) {
        Payment original = paymentRepository.findByUuidWithAllocations(paymentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Payment", paymentId));

        if (original.isReversal()) {
            throw new BusinessRuleException("A reversal cannot itself be reversed");
        }
        if (paymentRepository.existsByReversalOfId(original.getId())) {
            throw new BusinessRuleException(
                    "Payment %s has already been reversed".formatted(original.getReceiptNumber()));
        }

        Payment reversal = original.createReversal(
                numbering.next(NumberSequenceService.RECEIPT, "RCP"),
                request.reason(), currentUser.id(), clock.today());

        for (PaymentAllocation allocation : original.getAllocations()) {
            Invoice invoice = allocation.getInvoice();
            BigDecimal giveBack = allocation.getAllocatedAmount().negate();

            invoice.applyPayment(giveBack);
            invoiceRepository.save(invoice);
            reversal.addAllocation(new PaymentAllocation(invoice, giveBack));
        }

        original.setStatus(PaymentStatus.REVERSED);
        paymentRepository.save(original);

        Payment saved;
        try {
            saved = paymentRepository.saveAndFlush(reversal);
        } catch (DataIntegrityViolationException exception) {
            // uq_payments_reversal: two clerks reversing the same receipt at
            // the same instant. The constraint is what stops a double refund.
            throw new BusinessRuleException(
                    "Payment %s has already been reversed".formatted(original.getReceiptNumber()));
        }

        log.info("Reversed payment {} with {} ({})",
                original.getReceiptNumber(), saved.getReceiptNumber(), request.reason());

        return toResponse(saved);
    }

    // =====================================================================
    // Reading
    // =====================================================================

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> list(Pageable pageable) {
        return list(ClassScope.ALL, null, null, pageable);
    }

    /**
     * Receipts newest first, narrowed by the shared filter bar and a date range
     * (either end optional). Class and section are the payer's current
     * enrolment, as on every other list.
     */
    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> list(ClassScope scope, LocalDate from, LocalDate to, Pageable pageable) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessRuleException("The start date must not be after the end date");
        }
        Specification<Payment> spec = (root, query, cb) -> {
            var student = root.get("student");
            return cb.and(java.util.stream.Stream.of(
                            scope.onCampus(student, cb),
                            scope.enrolledIn(student, query, cb),
                            from == null ? null : cb.greaterThanOrEqualTo(root.get("paymentDate"), from),
                            to == null ? null : cb.lessThanOrEqualTo(root.get("paymentDate"), to))
                    .filter(Objects::nonNull)
                    .toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("paymentDate"), Sort.Order.desc("id")));
        Page<Payment> page = paymentRepository.findAll(spec, newestFirst);
        Map<Long, String> names = receiverNames(page.getContent());
        return PageResponse.from(page.map(payment -> build(payment, List.of(), names)));
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UUID id) {
        return toResponse(paymentRepository.findByUuidWithAllocations(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Payment", id)));
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> forStudent(UUID studentId) {
        Student student = findStudent(studentId);
        List<Payment> payments = paymentRepository.findForStudent(student.getId());
        Map<Long, String> names = receiverNames(payments);
        return payments.stream()
                .map(payment -> build(payment, List.of(), names))
                .toList();
    }

    /**
     * One day's receipts, totalled by collector and by method, for the cash
     * handover at closing time. Counts the same payments the collection
     * summary does -- completed ones, and reversals as negatives -- so the two
     * never disagree about a day.
     */
    @Transactional(readOnly = true)
    public DailyCollectionSheet dailySheet(LocalDate date, ClassScope scope) {
        LocalDate day = date == null ? clock.today() : date;
        List<Payment> payments = paymentsOn(day, scope);
        Map<Long, String> names = receiverNames(payments);

        BigDecimal total = BigDecimal.ZERO;
        Map<PaymentMethod, BigDecimal> byMethod = new java.util.EnumMap<>(PaymentMethod.class);
        // Keyed by user id; null groups payments with no recorded collector.
        Map<Long, List<Payment>> byCollector = new java.util.LinkedHashMap<>();
        for (Payment payment : payments) {
            total = total.add(payment.getAmount());
            byMethod.merge(payment.getMethod(), payment.getAmount(), BigDecimal::add);
            byCollector.computeIfAbsent(payment.getReceivedBy(), k -> new ArrayList<>()).add(payment);
        }

        List<DailyCollectionSheet.CollectorTotal> collectors = new ArrayList<>();
        byCollector.forEach((userId, taken) -> {
            BigDecimal sum = BigDecimal.ZERO;
            Map<PaymentMethod, BigDecimal> methods = new java.util.EnumMap<>(PaymentMethod.class);
            for (Payment payment : taken) {
                sum = sum.add(payment.getAmount());
                methods.merge(payment.getMethod(), payment.getAmount(), BigDecimal::add);
            }
            collectors.add(new DailyCollectionSheet.CollectorTotal(
                    userId == null ? null : names.get(userId), taken.size(),
                    Money.format(sum), formatByMethod(methods)));
        });
        collectors.sort(java.util.Comparator.comparing(
                DailyCollectionSheet.CollectorTotal::name,
                java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));

        return new DailyCollectionSheet(day, payments.size(), Money.format(total),
                formatByMethod(byMethod), collectors,
                payments.stream().map(payment -> build(payment, List.of(), names)).toList());
    }

    /**
     * The receipts dated one day, in the order taken: what the daily sheet
     * and the day's cash both count. An original that was later reversed
     * stays on its own day (REVERSED), and its reversal -- a minus receipt
     * dated the day it was done, credited to whoever did it -- on that day.
     */
    @Transactional(readOnly = true)
    public List<Payment> paymentsOn(LocalDate day, ClassScope scope) {
        Specification<Payment> spec = (root, query, cb) -> {
            var student = root.get("student");
            return cb.and(java.util.stream.Stream.of(
                            cb.equal(root.get("paymentDate"), day),
                            root.get("status").in(PaymentStatus.COMPLETED, PaymentStatus.REVERSED),
                            scope.onCampus(student, cb),
                            scope.enrolledIn(student, query, cb))
                    .filter(Objects::nonNull)
                    .toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return paymentRepository.findAll(spec, Sort.by("id"));
    }

    private static Map<String, String> formatByMethod(Map<PaymentMethod, BigDecimal> totals) {
        Map<String, String> formatted = new java.util.LinkedHashMap<>();
        totals.forEach((method, amount) -> formatted.put(method.name(), Money.format(amount)));
        return formatted;
    }

    private Student findStudent(UUID id) {
        return studentRepository.findByUuid(id)
                .filter(student -> !student.isDeleted())
                .orElseThrow(() -> ResourceNotFoundException.of("Student", id));
    }

    /** One invoice's share of a payment, before anything is written. */
    private record Allocation(Invoice invoice, BigDecimal amount) {
    }

    // =====================================================================
    // Mapping
    // =====================================================================

    /**
     * Names of the people who took these payments, in one query.
     *
     * <p>Batched because a receipts page shows twenty payments and asking per
     * row would be twenty lookups. Tenant-filtered like every user query.
     */
    private Map<Long, String> receiverNames(List<Payment> payments) {
        List<Long> ids = payments.stream().map(Payment::getReceivedBy)
                .filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, User::fullName, (a, b) -> a));
    }

    private PaymentResponse toResponse(Payment payment) {
        List<PaymentAllocationResponse> allocations = payment.getAllocations().stream()
                .map(allocation -> new PaymentAllocationResponse(
                        allocation.getInvoice().getUuid(),
                        allocation.getInvoice().getInvoiceNumber(),
                        Money.format(allocation.getAllocatedAmount()),
                        Money.format(allocation.getInvoice().getBalanceAmount())))
                .toList();

        return build(payment, allocations, receiverNames(List.of(payment)));
    }

    private static PaymentResponse build(Payment payment,
                                         List<PaymentAllocationResponse> allocations,
                                         Map<Long, String> receiverNames) {
        return new PaymentResponse(
                payment.getUuid(), payment.getReceiptNumber(),
                payment.getStudent().getUuid(), payment.getStudent().fullName(),
                payment.getStudent().getAdmissionNumber(),
                Money.format(payment.getAmount()),
                payment.getMethod(), payment.getReferenceNumber(),
                payment.getPaymentDate(), payment.getStatus(),
                payment.isReversal(),
                payment.isReversal() ? payment.getReversalOf().getReceiptNumber() : null,
                payment.getNotes(),
                // Paid online by the parent: nobody at the school took it.
                payment.getReceivedBy() == null
                        ? (payment.getMethod() == PaymentMethod.ONLINE ? "Online" : null)
                        : receiverNames.get(payment.getReceivedBy()),
                allocations);
    }
}
