package com.schoolmanagement.payroll;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.numbering.NumberSequenceService;
import com.schoolmanagement.common.storage.ImageUpload;
import com.schoolmanagement.finance.Expense;
import com.schoolmanagement.finance.ExpenseRepository;
import com.schoolmanagement.finance.FeePrintService;
import com.schoolmanagement.finance.IndianAmountWords;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.payroll.dto.ApproveLoanRequest;
import com.schoolmanagement.payroll.dto.CreateLoanRequest;
import com.schoolmanagement.payroll.dto.LoanDetail;
import com.schoolmanagement.payroll.dto.LoanReceiptPrint;
import com.schoolmanagement.payroll.dto.LoanRepaymentRequest;
import com.schoolmanagement.payroll.dto.LoanRepaymentResponse;
import com.schoolmanagement.payroll.dto.LoanResponse;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Staff loans: interest-free advances, repaid from salary.
 *
 * <p>Anyone with payroll:manage records a request, a repayment by hand, or
 * withdraws a request. Only loan:approve -- school admins -- approves or
 * rejects (owner decision, 2026-10-01). Approving records how the money was
 * handed over, as an expense under "Staff loans", so the cash book shows it
 * going out. From the start month, generating salaries deducts it.
 */
@Service
public class LoanService {

    private static final Logger log = LoggerFactory.getLogger(LoanService.class);

    /** The expense category loans handed over are recorded under. */
    static final String EXPENSE_CATEGORY = "Staff loans";

    private final StaffLoanRepository loans;
    private final StaffLoanRepaymentRepository repayments;
    private final StaffLoanSkipRepository skips;
    private final SalarySlipLineRepository slipLines;
    private final StaffRepository staffRepository;
    private final ExpenseRepository expenses;
    private final NumberSequenceService numbering;
    private final LoanLedger ledger;
    private final CurrentUser currentUser;
    private final SchoolClock clock;
    private final SchoolRepository schools;
    private final UserRepository users;
    private final OwnRecord own;

    public LoanService(StaffLoanRepository loans,
                       StaffLoanRepaymentRepository repayments,
                       StaffLoanSkipRepository skips,
                       SalarySlipLineRepository slipLines,
                       StaffRepository staffRepository,
                       ExpenseRepository expenses,
                       NumberSequenceService numbering,
                       LoanLedger ledger,
                       CurrentUser currentUser,
                       SchoolClock clock,
                       SchoolRepository schools,
                       UserRepository users,
                       OwnRecord own) {
        this.loans = loans;
        this.repayments = repayments;
        this.skips = skips;
        this.slipLines = slipLines;
        this.staffRepository = staffRepository;
        this.expenses = expenses;
        this.numbering = numbering;
        this.ledger = ledger;
        this.currentUser = currentUser;
        this.clock = clock;
        this.schools = schools;
        this.users = users;
        this.own = own;
    }

    // =====================================================================
    // Reading
    // =====================================================================

    /** Newest first; every status when none is given. */
    @Transactional(readOnly = true)
    public List<LoanResponse> list(StaffLoanStatus status) {
        Set<StaffLoanStatus> statuses = status == null ? EnumSet.allOf(StaffLoanStatus.class) : EnumSet.of(status);
        return loans.findByStatuses(statuses).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public LoanDetail get(UUID id) {
        StaffLoan loan = find(id);

        // In the order things were recorded -- a slip when it was issued, a
        // repayment by hand when it was entered, drafts last -- so the balance
        // after each line matches what that slip and that receipt printed.
        record Item(Instant recorded, String period, LoanDetail.Entry entry) {
        }
        List<Item> items = new ArrayList<>();
        for (SalarySlipLine line : slipLines.findForLoan(loan.getId())) {
            SalarySlip slip = line.getSlip();
            LocalDate monthEnd = YearMonth.parse(slip.getPayPeriod()).atEndOfMonth();
            Instant recorded = slip.getIssuedAt() != null ? slip.getIssuedAt() : Instant.MAX;
            items.add(new Item(recorded, slip.getPayPeriod(), new LoanDetail.Entry("SALARY", slip.getPayPeriod(), monthEnd,
                    slip.getUuid(), slip.getSlipNumber(), slip.getStatus(), null, null, null,
                    Money.format(line.getAmount()), null)));
        }
        for (StaffLoanRepayment repayment : repayments.findForLoan(loan.getId())) {
            items.add(new Item(repayment.getCreatedAt(), "", new LoanDetail.Entry("CASH", null, repayment.getPaidOn(),
                    null, null, null, repayment.getReference(), repayment.getUuid(), repayment.getReceiptNumber(),
                    Money.format(repayment.getAmount()), null)));
        }
        items.sort(Comparator.comparing(Item::recorded).thenComparing(Item::period));

        // A running balance, counting drafts too: theirs is what it would be once issued.
        BigDecimal balance = loan.getAmount();
        List<LoanDetail.Entry> history = new ArrayList<>();
        for (Item item : items) {
            LoanDetail.Entry e = item.entry();
            balance = balance.subtract(new BigDecimal(e.amount()));
            history.add(new LoanDetail.Entry(e.source(), e.period(), e.date(), e.slipId(), e.slipNumber(),
                    e.slipStatus(), e.reference(), e.repaymentId(), e.receiptNumber(), e.amount(),
                    Money.format(balance.max(BigDecimal.ZERO))));
        }

        List<String> skipped = skips.findByLoanIdOrderByPayPeriod(loan.getId()).stream()
                .map(StaffLoanSkip::getPayPeriod).toList();
        return new LoanDetail(toResponse(loan), history, skipped);
    }

    // =====================================================================
    // Requesting and deciding
    // =====================================================================

    @Transactional
    public LoanResponse request(CreateLoanRequest request) {
        Staff staff = staffRepository.findByUuid(request.staffId())
                .filter(s -> s.getDeletedAt() == null)
                .orElseThrow(() -> ResourceNotFoundException.of("Staff", request.staffId()));
        if (staff.getStatus() != StaffStatus.ACTIVE && staff.getStatus() != StaffStatus.ON_LEAVE) {
            throw new BusinessRuleException("%s is not on the payroll, so a loan cannot be repaid from salary"
                    .formatted(staff.fullName()));
        }
        PayrollService.parseMonth(request.startPeriod());

        BigDecimal instalment = instalment(request);
        StaffLoan loan = new StaffLoan(staff, numbering.next(NumberSequenceService.LOAN, "LN"),
                request.amount(), instalment, request.startPeriod(), request.reason().trim(), currentUser.id());
        StaffLoan saved = loans.save(loan);
        log.info("Loan {} requested for staff {}", saved.getLoanNumber(), staff.getId());
        return toResponse(saved);
    }

    /** The instalment given, or the amount over the months given rounded up to the rupee. */
    private static BigDecimal instalment(CreateLoanRequest request) {
        if ((request.instalment() == null) == (request.months() == null)) {
            throw new BusinessRuleException("Give either the monthly instalment or the number of months, not both");
        }
        BigDecimal instalment = request.instalment() != null
                ? request.instalment()
                : request.amount().divide(BigDecimal.valueOf(request.months()), 0, RoundingMode.UP)
                        .setScale(2, RoundingMode.UNNECESSARY);
        if (instalment.compareTo(request.amount()) > 0) {
            if (request.instalment() != null) {
                throw new BusinessRuleException("The instalment cannot be more than the loan");
            }
            instalment = request.amount();
        }
        return instalment;
    }

    /**
     * Approves a request and records the money handed over, as an expense
     * under "Staff loans". Salary deducts it from the start month.
     */
    @Transactional
    public LoanResponse approve(UUID id, ApproveLoanRequest request) {
        StaffLoan loan = requested(id);
        own.refuseOwnLoan(loan, "approve it");
        if (request.disbursedOn().isAfter(clock.today())) {
            throw new BusinessRuleException("The date the money was handed over cannot be in the future");
        }
        String reference = reference(request.method(), request.reference());

        Long by = currentUser.id();
        Staff staff = loan.getStaff();
        Expense expense = new Expense(EXPENSE_CATEGORY,
                "Loan %s to %s (%s)".formatted(loan.getLoanNumber(), staff.fullName(), staff.getEmployeeNumber()),
                loan.getAmount(), request.disbursedOn());
        expense.setPaymentMethod(request.method());
        expense.setReferenceNumber(reference);
        expense.setVendor(staff.fullName().length() <= 150 ? staff.fullName() : staff.fullName().substring(0, 150));
        expense.setCampus(staff.getCampus());
        expense.setRecordedBy(by);

        loan.approve(by, clock.now(), request.disbursedOn(), request.method(), reference,
                expenses.save(expense).getId());
        log.info("Loan {} approved", loan.getLoanNumber());
        return toResponse(loans.save(loan));
    }

    @Transactional
    public LoanResponse reject(UUID id, String reason) {
        StaffLoan loan = requested(id);
        own.refuseOwnLoan(loan, "decide on it");
        loan.decline(StaffLoanStatus.REJECTED, reason.trim(), currentUser.id());
        return toResponse(loans.save(loan));
    }

    /** Withdraws a request before a decision. An approved loan is settled by repaying it instead. */
    @Transactional
    public LoanResponse cancel(UUID id, String reason) {
        StaffLoan loan = requested(id);
        loan.decline(StaffLoanStatus.CANCELLED, reason.trim(), currentUser.id());
        return toResponse(loans.save(loan));
    }

    // =====================================================================
    // Repaying by hand
    // =====================================================================

    /**
     * Money paid back outside salary, to settle early, with a numbered
     * receipt to print straight away. It closes the loan when nothing is left. A draft slip that was set to deduct more than is
     * now left is put right by generating the month again; issuing it as it
     * stands is refused.
     */
    @Transactional
    public LoanRepaymentResponse repay(UUID id, LoanRepaymentRequest request) {
        StaffLoan loan = find(id);
        own.refuseOwnLoan(loan, "record a repayment on it");
        if (loan.getStatus() != StaffLoanStatus.APPROVED) {
            throw new BusinessRuleException(loan.getStatus() == StaffLoanStatus.CLOSED
                    ? "This loan is already repaid"
                    : "Only an approved loan can be repaid");
        }
        if (request.paidOn().isAfter(clock.today())) {
            throw new BusinessRuleException("The payment date cannot be in the future");
        }
        BigDecimal left = ledger.remaining(loan);
        if (request.amount().compareTo(left) > 0) {
            throw new BusinessRuleException("Only %s is left to repay on this loan".formatted(Money.format(left)));
        }
        String reference = reference(request.method(), request.reference());

        StaffLoanRepayment repayment = repayments.saveAndFlush(new StaffLoanRepayment(loan,
                numbering.next(NumberSequenceService.LOAN_RECEIPT, "LR"), request.amount(), request.paidOn(),
                request.method(), reference, currentUser.id()));
        ledger.refresh(loan);
        return new LoanRepaymentResponse(repayment.getUuid(), repayment.getReceiptNumber(),
                toResponse(loans.save(loan)));
    }

    /**
     * A repayment's receipt, laid out like a fee receipt. "Left after" is the
     * loan less what had been repaid by then: this repayment and those by
     * hand before it, and salary slips issued before it was recorded.
     */
    @Transactional(readOnly = true)
    public LoanReceiptPrint receipt(UUID repaymentId) {
        StaffLoanRepayment repayment = repayments.findByUuidWithLoan(repaymentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Loan repayment", repaymentId));
        StaffLoan loan = repayment.getLoan();
        Staff staff = loan.getStaff();
        Long schoolId = TenantContext.require();
        School school = schools.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));

        BigDecimal leftAfter = loan.getAmount()
                .subtract(repayments.totalThrough(loan.getId(), repayment.getId()))
                .subtract(slipLines.repaidFromSalaryBy(loan.getId(), repayment.getCreatedAt()))
                .max(BigDecimal.ZERO);
        String receivedBy = repayment.getRecordedBy() == null ? null
                : users.findById(repayment.getRecordedBy()).map(User::fullName).orElse(null);

        return new LoanReceiptPrint(
                FeePrintService.letterhead(school), repayment.getReceiptNumber(), repayment.getPaidOn(),
                staff.fullName(), staff.getEmployeeNumber(), staff.getDesignation(), loan.getLoanNumber(),
                Money.format(loan.getAmount()), Money.format(repayment.getAmount()),
                "INR".equalsIgnoreCase(school.getCurrency()) ? IndianAmountWords.rupees(repayment.getAmount()) : null,
                repayment.getPaymentMethod(), repayment.getReference(), receivedBy, Money.format(leftAfter));
    }

    // =====================================================================

    private StaffLoan find(UUID id) {
        return loans.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Staff loan", id));
    }

    private StaffLoan requested(UUID id) {
        StaffLoan loan = find(id);
        if (loan.getStatus() != StaffLoanStatus.REQUESTED) {
            throw new BusinessRuleException("This loan is already %s".formatted(loan.getStatus().name().toLowerCase()));
        }
        return loan;
    }

    private static String reference(PaymentMethod method, String given) {
        String reference = given == null || given.isBlank() ? null : given.trim();
        if (method.requiresReference() && reference == null) {
            throw new BusinessRuleException("A %s payment needs a reference number"
                    .formatted(method.name().toLowerCase().replace('_', ' ')));
        }
        return reference;
    }

    private LoanResponse toResponse(StaffLoan loan) {
        Staff staff = loan.getStaff();
        boolean counting = loan.getStatus() == StaffLoanStatus.APPROVED || loan.getStatus() == StaffLoanStatus.CLOSED;
        BigDecimal repaid = counting ? ledger.repaid(loan) : BigDecimal.ZERO;
        return new LoanResponse(
                loan.getUuid(), loan.getLoanNumber(), loan.getStatus(),
                staff.getUuid(), staff.fullName(), staff.getEmployeeNumber(), staff.getDesignation(),
                ImageUpload.apiPath("/staff/" + staff.getUuid() + "/photo", staff.getPhotoUrl()),
                Money.format(loan.getAmount()), Money.format(loan.getInstalment()), loan.getStartPeriod(),
                loan.getReason(), Money.format(repaid),
                Money.format(counting ? loan.getAmount().subtract(repaid).max(BigDecimal.ZERO) : loan.getAmount()),
                loan.getCreatedAt(), loan.getApprovedAt(), loan.getDisbursedOn(), loan.getDisbursementMethod(),
                loan.getDisbursementReference(), loan.getDecisionNote(), loan.getClosedAt(),
                own.isMine(staff));
    }
}
