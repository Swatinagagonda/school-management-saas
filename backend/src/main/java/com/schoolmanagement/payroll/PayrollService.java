package com.schoolmanagement.payroll;

import com.schoolmanagement.attendance.AttendanceCalendarService;
import com.schoolmanagement.attendance.AttendanceSettings;
import com.schoolmanagement.attendance.Holiday;
import com.schoolmanagement.attendance.HolidayRepository;
import com.schoolmanagement.attendance.staff.StaffAttendance;
import com.schoolmanagement.attendance.staff.StaffAttendanceRepository;
import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.numbering.NumberSequenceService;
import com.schoolmanagement.common.storage.ImageUpload;
import com.schoolmanagement.finance.Expense;
import com.schoolmanagement.finance.ExpenseRepository;
import com.schoolmanagement.finance.FeePrintService;
import com.schoolmanagement.finance.IndianAmountWords;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.payroll.dto.CreateSlipRequest;
import com.schoolmanagement.payroll.dto.GenerateSalaryResult;
import com.schoolmanagement.payroll.dto.PaySlipRequest;
import com.schoolmanagement.payroll.dto.PayrollSettingsRequest;
import com.schoolmanagement.payroll.dto.PayrollSettingsResponse;
import com.schoolmanagement.payroll.dto.SalaryMonth;
import com.schoolmanagement.payroll.dto.SalarySlipResponse;
import com.schoolmanagement.payroll.dto.SalarySlipSheet;
import com.schoolmanagement.payroll.dto.SlipLineRequest;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffRepository;
import com.schoolmanagement.people.staff.StaffStatus;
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
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Staff salaries: a slip per person per month, worked out from the staff
 * register by {@link SalaryCalculator}.
 *
 * <p>A slip moves Draft &rarr; Issued &rarr; Paid. While a draft, generating
 * the month again works it out afresh from the latest attendance, keeping
 * the bonuses and deductions added to it. Once issued its figures are fixed.
 * Paying records an expense, so the accounts show salaries going out.
 *
 * <p>Generating also deducts each approved staff loan's instalment, capped so
 * net pay never goes below zero, unless the month is skipped for that loan.
 * The loan's balance moves when the slip is issued (see {@link LoanLedger}).
 */
@Service
public class PayrollService {

    private static final Logger log = LoggerFactory.getLogger(PayrollService.class);

    /** The expense category salaries are recorded under. */
    static final String EXPENSE_CATEGORY = "Staff salaries";

    private final SalarySlipRepository slips;
    private final PayrollSettingsRepository settingsRepository;
    private final StaffRepository staffRepository;
    private final StaffAttendanceRepository attendance;
    private final AttendanceCalendarService calendar;
    private final HolidayRepository holidays;
    private final ExpenseRepository expenses;
    private final NumberSequenceService numbering;
    private final SchoolRepository schools;
    private final CurrentUser currentUser;
    private final SchoolClock clock;
    private final StaffLoanRepository loans;
    private final StaffLoanSkipRepository skips;
    private final LoanLedger ledger;
    private final OwnRecord own;

    public PayrollService(SalarySlipRepository slips,
                          PayrollSettingsRepository settingsRepository,
                          StaffRepository staffRepository,
                          StaffAttendanceRepository attendance,
                          AttendanceCalendarService calendar,
                          HolidayRepository holidays,
                          ExpenseRepository expenses,
                          NumberSequenceService numbering,
                          SchoolRepository schools,
                          CurrentUser currentUser,
                          SchoolClock clock,
                          StaffLoanRepository loans,
                          StaffLoanSkipRepository skips,
                          LoanLedger ledger,
                          OwnRecord own) {
        this.slips = slips;
        this.settingsRepository = settingsRepository;
        this.staffRepository = staffRepository;
        this.attendance = attendance;
        this.calendar = calendar;
        this.holidays = holidays;
        this.expenses = expenses;
        this.numbering = numbering;
        this.schools = schools;
        this.currentUser = currentUser;
        this.clock = clock;
        this.loans = loans;
        this.skips = skips;
        this.ledger = ledger;
        this.own = own;
    }

    // =====================================================================
    // Settings
    // =====================================================================

    @Transactional(readOnly = true)
    public PayrollSettingsResponse settings() {
        return toResponse(settingsEntity());
    }

    @Transactional
    public PayrollSettingsResponse updateSettings(PayrollSettingsRequest request) {
        PayrollSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElseGet(PayrollSettings::new);
        settings.setDayBasis(request.dayBasis());
        settings.setLatesPerDayCut(request.latesPerDayCut());
        return toResponse(settingsRepository.save(settings));
    }

    /** The school's settings, or the defaults, unsaved: a read never writes a row. */
    private PayrollSettings settingsEntity() {
        return settingsRepository.findFirstByOrderByIdAsc().orElseGet(PayrollSettings::new);
    }

    private static PayrollSettingsResponse toResponse(PayrollSettings settings) {
        return new PayrollSettingsResponse(settings.getDayBasis(), settings.getLatesPerDayCut());
    }

    // =====================================================================
    // Generating
    // =====================================================================

    /**
     * A draft slip for everyone on the payroll this month: staff who are
     * active or on leave, and had joined by the month's end. Drafts already
     * there are worked out again; issued and paid slips are left alone.
     */
    @Transactional
    public GenerateSalaryResult generate(String period) {
        YearMonth month = payableMonth(period);
        Context context = context(month);
        Map<Long, SalarySlip> existing = new HashMap<>();
        for (SalarySlip slip : slips.findForPeriod(period)) {
            if (slip.getStatus() != SalarySlipStatus.CANCELLED) {
                existing.put(slip.getStaff().getId(), slip);
            }
        }

        int created = 0;
        int refreshed = 0;
        int locked = 0;
        List<GenerateSalaryResult.Skipped> skipped = new ArrayList<>();

        for (Staff staff : onPayroll(month)) {
            SalarySlip slip = existing.get(staff.getId());
            if (slip != null && !slip.isDraft()) {
                locked++;
                continue;
            }
            String problem = whyNotPayable(staff, month);
            if (problem != null) {
                skipped.add(new GenerateSalaryResult.Skipped(staff.getUuid(), staff.fullName(), problem));
                continue;
            }
            if (slip == null) {
                slip = new SalarySlip(staff, nextNumber(), period);
                created++;
            } else {
                refreshed++;
            }
            workOut(slip, staff, month, context);
            slips.save(slip);
        }

        log.info("Generated salaries for {}: {} new, {} refreshed, {} locked, {} skipped",
                period, created, refreshed, locked, skipped.size());
        return new GenerateSalaryResult(period, created, refreshed, locked, skipped);
    }

    /**
     * One person's slip for a month, whatever their status: the way to pay
     * someone who left during the month. A draft already there is worked out
     * again.
     */
    @Transactional
    public SalarySlipResponse generateOne(CreateSlipRequest request) {
        YearMonth month = payableMonth(request.period());
        Staff staff = staffRepository.findByUuid(request.staffId())
                .filter(s -> s.getDeletedAt() == null)
                .orElseThrow(() -> ResourceNotFoundException.of("Staff", request.staffId()));

        SalarySlip slip = slips.findLive(staff.getId(), request.period()).orElse(null);
        if (slip != null && !slip.isDraft()) {
            throw new BusinessRuleException("%s already has an issued salary slip for %s"
                    .formatted(staff.fullName(), monthName(month)));
        }
        String problem = whyNotPayable(staff, month);
        if (problem != null) {
            throw new BusinessRuleException(staff.fullName() + ": " + problem);
        }
        if (slip == null) {
            slip = new SalarySlip(staff, nextNumber(), request.period());
        }
        workOut(slip, staff, month, context(month));
        return toResponse(slips.save(slip));
    }

    /** What is the same for everyone in a month: the rule, the weekly offs, the holidays, the register. */
    private record Context(PayrollSettings settings, AttendanceSettings week, List<Holiday> holidays,
                           Map<Long, Map<LocalDate, StaffAttendanceStatus>> register) {
    }

    private Context context(YearMonth month) {
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        Map<Long, Map<LocalDate, StaffAttendanceStatus>> register = new HashMap<>();
        for (StaffAttendance day : attendance.findBetween(from, to)) {
            register.computeIfAbsent(day.getStaff().getId(), id -> new HashMap<>())
                    .put(day.getAttendanceDate(), day.getStatus());
        }
        return new Context(settingsEntity(), calendar.settings(),
                holidays.findAllByHolidayDateBetweenOrderByHolidayDateAsc(from, to), register);
    }

    private void workOut(SalarySlip slip, Staff staff, YearMonth month, Context context) {
        Long campusId = staff.getCampus() == null ? null : staff.getCampus().getId();
        // A school-wide holiday, or one for this person's own campus.
        Predicate<LocalDate> isOffDay = day -> !context.week().isWorkingDay(day.getDayOfWeek())
                || context.holidays().stream().anyMatch(h -> h.getHolidayDate().equals(day)
                        && (h.getCampus() == null || Objects.equals(h.getCampus().getId(), campusId)));

        PayrollSettings rule = context.settings();
        SalaryCalculator.Figures figures = SalaryCalculator.work(
                staff.getBasicSalary(), month, rule.getDayBasis(), rule.getLatesPerDayCut(), isOffDay,
                staff.getJoiningDate(), context.register().getOrDefault(staff.getId(), Map.of()));
        slip.apply(figures, staff.getBasicSalary(), rule.getDayBasis(), rule.getLatesPerDayCut(), clock.now());
        deductLoans(slip, staff);
    }

    /**
     * Each approved loan's instalment, oldest loan first, worked out afresh:
     * never more than is left to repay (counting what other slips have set
     * aside), never more than the pay left on the slip, and not at all in a
     * month skipped for it.
     */
    private void deductLoans(SalarySlip slip, Staff staff) {
        slip.removeLoanRepayments();
        for (StaffLoan loan : loans.findBeingRepaid(staff.getId())) {
            if (!loan.deductsIn(slip.getPayPeriod())
                    || skips.existsByLoanIdAndPayPeriod(loan.getId(), slip.getPayPeriod())) {
                continue;
            }
            BigDecimal amount = loan.getInstalment()
                    .min(ledger.availableTo(loan, slip.getId()))
                    .min(slip.getNetPay());
            if (amount.signum() > 0) {
                slip.addLoanRepayment(loan, amount);
            }
        }
    }

    private List<Staff> onPayroll(YearMonth month) {
        return Stream.of(StaffStatus.ACTIVE, StaffStatus.ON_LEAVE)
                .flatMap(status -> staffRepository
                        .findAllByStatusAndDeletedAtIsNullOrderByFirstNameAscLastNameAsc(status).stream())
                .filter(staff -> staff.getJoiningDate() == null
                        || !staff.getJoiningDate().isAfter(month.atEndOfMonth()))
                .sorted((a, b) -> a.fullName().compareToIgnoreCase(b.fullName()))
                .toList();
    }

    private static String whyNotPayable(Staff staff, YearMonth month) {
        if (staff.getBasicSalary() == null || staff.getBasicSalary().signum() == 0) {
            return "No basic salary on their profile";
        }
        if (staff.getJoiningDate() != null && staff.getJoiningDate().isAfter(month.atEndOfMonth())) {
            return "Joins on " + staff.getJoiningDate();
        }
        return null;
    }

    /** A month up to the current one: a salary is never worked out for a month not yet begun. */
    private YearMonth payableMonth(String period) {
        YearMonth month = parseMonth(period);
        if (month.isAfter(YearMonth.from(clock.today()))) {
            throw new BusinessRuleException("Salaries cannot be worked out for %s yet: the month has not started"
                    .formatted(monthName(month)));
        }
        return month;
    }

    private String nextNumber() {
        return numbering.next(NumberSequenceService.SALARY, "SAL");
    }

    // =====================================================================
    // Bonuses and deductions
    // =====================================================================

    @Transactional
    public SalarySlipResponse addLine(UUID slipId, SlipLineRequest request) {
        SalarySlip slip = draft(slipId, "added to");
        own.refuseOwnSlip(slip, "change");
        if (request.kind() == SlipLineKind.DEDUCTION && slip.netWithDeduction(request.amount()).signum() < 0) {
            throw new BusinessRuleException("That deduction is more than the %s left to pay on this slip"
                    .formatted(Money.format(slip.getNetPay())));
        }
        slip.addLine(request.kind(), request.label().trim(), request.amount());
        return toResponse(slips.save(slip));
    }

    @Transactional
    public SalarySlipResponse removeLine(UUID slipId, UUID lineId) {
        SalarySlip slip = draft(slipId, "changed");
        own.refuseOwnSlip(slip, "change");
        if (slip.getLines().stream().anyMatch(line -> line.getUuid().equals(lineId) && line.getLoan() != null)) {
            throw new BusinessRuleException("A loan repayment is not removed by hand. Skip this month for the loan instead.");
        }
        if (!slip.removeLine(lineId)) {
            throw ResourceNotFoundException.of("Salary slip line", lineId);
        }
        return toResponse(slips.save(slip));
    }

    /** Not this month: the loan is not deducted from this slip, and generating again keeps it that way. */
    @Transactional
    public SalarySlipResponse skipLoan(UUID slipId, UUID loanId) {
        SalarySlip slip = draft(slipId, "changed");
        own.refuseOwnSlip(slip, "change");
        StaffLoan loan = loanOnSlip(slip, loanId);
        if (!skips.existsByLoanIdAndPayPeriod(loan.getId(), slip.getPayPeriod())) {
            skips.save(new StaffLoanSkip(loan, slip.getPayPeriod()));
        }
        slip.removeLoanRepayment(loan.getId());
        return toResponse(slips.save(slip));
    }

    /** Takes back a skip: the loan is deducted from this slip after all. */
    @Transactional
    public SalarySlipResponse unskipLoan(UUID slipId, UUID loanId) {
        SalarySlip slip = draft(slipId, "changed");
        own.refuseOwnSlip(slip, "change");
        StaffLoan loan = loanOnSlip(slip, loanId);
        skips.findByLoanIdAndPayPeriod(loan.getId(), slip.getPayPeriod()).ifPresent(skips::delete);
        skips.flush();
        deductLoans(slip, slip.getStaff());
        return toResponse(slips.save(slip));
    }

    private StaffLoan loanOnSlip(SalarySlip slip, UUID loanId) {
        StaffLoan loan = loans.findByUuid(loanId)
                .orElseThrow(() -> ResourceNotFoundException.of("Staff loan", loanId));
        if (!loan.getStaff().getId().equals(slip.getStaff().getId())) {
            throw ResourceNotFoundException.of("Staff loan", loanId);
        }
        return loan;
    }

    // =====================================================================
    // Issue, pay, cancel
    // =====================================================================

    @Transactional
    public SalarySlipResponse issue(UUID slipId) {
        SalarySlip slip = draft(slipId, "issued");
        own.refuseOwnSlip(slip, "issue");
        requireNotNegative(slip);
        String overdrawn = overdrawnLoan(slip);
        if (overdrawn != null) {
            throw new BusinessRuleException(overdrawn);
        }
        slip.issue(currentUser.id(), clock.now());
        SalarySlip saved = slips.save(slip);
        refreshLoans(saved);
        return toResponse(saved);
    }

    /**
     * Why a draft's loan repayment would take more than is left on the loan
     * -- a repayment by hand since the month was generated -- or null.
     */
    private String overdrawnLoan(SalarySlip slip) {
        for (SalarySlipLine line : slip.getLines()) {
            if (line.getLoan() == null) {
                continue;
            }
            BigDecimal left = ledger.leftBesides(line.getLoan(), slip.getId());
            if (line.getAmount().compareTo(left) > 0) {
                return "Loan %s has only %s left to repay, less than this slip deducts. Generate the month again."
                        .formatted(line.getLoan().getLoanNumber(), Money.format(left.max(BigDecimal.ZERO)));
            }
        }
        return null;
    }

    private void refreshLoans(SalarySlip slip) {
        slip.getLines().stream()
                .map(SalarySlipLine::getLoan)
                .filter(Objects::nonNull)
                .distinct()
                .forEach(ledger::refresh);
    }

    /**
     * Issues every draft for a month that can be issued. One with deductions
     * larger than the pay, or a loan repayment larger than the loan has left,
     * stays a draft -- and so does the caller's own slip, for someone else.
     */
    @Transactional
    public SalaryMonth issueAll(String period) {
        parseMonth(period);
        Long by = currentUser.id();
        for (SalarySlip slip : slips.findForPeriod(period)) {
            if (slip.isDraft() && slip.getNetPay().signum() >= 0 && overdrawnLoan(slip) == null
                    && !own.isMine(slip.getStaff())) {
                slip.issue(by, clock.now());
                slips.saveAndFlush(slip);
                refreshLoans(slip);
            }
        }
        return month(period);
    }

    /**
     * Records an issued slip as paid, and the payment as an expense under
     * "Staff salaries" so the accounts show the money going out.
     */
    @Transactional
    public SalarySlipResponse pay(UUID slipId, PaySlipRequest request) {
        SalarySlip slip = find(slipId);
        own.refuseOwnSlip(slip, "record the payment of");
        if (slip.getStatus() != SalarySlipStatus.ISSUED) {
            throw new BusinessRuleException(switch (slip.getStatus()) {
                case DRAFT -> "Issue the slip before marking it paid";
                case PAID -> "This slip is already paid";
                default -> "A cancelled slip cannot be paid";
            });
        }
        if (request.paidOn().isAfter(clock.today())) {
            throw new BusinessRuleException("The payment date cannot be in the future");
        }
        String reference = request.reference() == null || request.reference().isBlank()
                ? null : request.reference().trim();
        if (request.method().requiresReference() && reference == null) {
            throw new BusinessRuleException("A %s payment needs a reference number"
                    .formatted(request.method().name().toLowerCase().replace('_', ' ')));
        }

        Long by = currentUser.id();
        Long expenseId = null;
        if (slip.getNetPay().signum() > 0) {
            Staff staff = slip.getStaff();
            Expense expense = new Expense(EXPENSE_CATEGORY,
                    "Salary for %s: %s (%s), slip %s".formatted(monthName(YearMonth.parse(slip.getPayPeriod())),
                            staff.fullName(), staff.getEmployeeNumber(), slip.getSlipNumber()),
                    slip.getNetPay(), request.paidOn());
            expense.setPaymentMethod(request.method());
            expense.setReferenceNumber(reference);
            expense.setVendor(truncate(staff.fullName(), 150));
            expense.setCampus(staff.getCampus());
            expense.setRecordedBy(by);
            expenseId = expenses.save(expense).getId();
        }
        slip.pay(request.paidOn(), request.method(), reference, by, expenseId);
        return toResponse(slips.save(slip));
    }

    /**
     * Withdraws an issued slip, keeping it with the reason. A paid slip
     * cannot be cancelled -- the money has gone -- and is put right with a
     * bonus or deduction next month.
     */
    @Transactional
    public SalarySlipResponse cancel(UUID slipId, String reason) {
        SalarySlip slip = find(slipId);
        own.refuseOwnSlip(slip, "cancel");
        switch (slip.getStatus()) {
            case DRAFT -> throw new BusinessRuleException("A draft is not cancelled; delete it instead");
            case PAID -> throw new BusinessRuleException(
                    "A paid slip cannot be cancelled. Put it right with a bonus or deduction next month.");
            case CANCELLED -> throw new BusinessRuleException("This slip is already cancelled");
            default -> {
            }
        }
        slip.cancel(reason.trim(), currentUser.id(), clock.now());
        SalarySlip saved = slips.saveAndFlush(slip);
        // The instalments on it are owed again: a loan it closed reopens.
        refreshLoans(saved);
        return toResponse(saved);
    }

    /** A draft can go: nothing has been promised yet. */
    @Transactional
    public void deleteDraft(UUID slipId) {
        SalarySlip slip = draft(slipId, "deleted");
        own.refuseOwnSlip(slip, "delete");
        slips.delete(slip);
    }

    // =====================================================================
    // Reading
    // =====================================================================

    @Transactional(readOnly = true)
    public SalaryMonth month(String period) {
        YearMonth month = parseMonth(period);
        List<SalarySlipResponse> list = slips.findForPeriod(period).stream().map(this::toResponse).toList();

        int drafts = 0;
        int issued = 0;
        int paid = 0;
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal paidTotal = BigDecimal.ZERO;
        for (SalarySlipResponse slip : list) {
            if (slip.status() == SalarySlipStatus.CANCELLED) {
                continue;
            }
            BigDecimal amount = new BigDecimal(slip.netPay());
            net = net.add(amount);
            switch (slip.status()) {
                case DRAFT -> drafts++;
                case ISSUED -> issued++;
                case PAID -> {
                    paid++;
                    paidTotal = paidTotal.add(amount);
                }
                default -> {
                }
            }
        }
        boolean monthOver = clock.today().isAfter(month.atEndOfMonth());
        int eligible = month.isAfter(YearMonth.from(clock.today())) ? 0 : onPayroll(month).size();
        return new SalaryMonth(period, monthOver, eligible,
                new SalaryMonth.Totals(drafts + issued + paid, drafts, issued, paid,
                        Money.format(net), Money.format(paidTotal), Money.format(net.subtract(paidTotal))),
                list);
    }

    @Transactional(readOnly = true)
    public SalarySlipResponse get(UUID slipId) {
        return toResponse(find(slipId));
    }

    // =====================================================================
    // Printing
    // =====================================================================

    /** One slip to print. A draft prints too, marked as one, so it can be checked on paper. */
    @Transactional(readOnly = true)
    public SalarySlipSheet print(UUID slipId) {
        SalarySlip slip = find(slipId);
        if (slip.getStatus() == SalarySlipStatus.CANCELLED) {
            throw new BusinessRuleException("A cancelled slip cannot be printed");
        }
        return sheet(List.of(slip));
    }

    /** Every issued and paid slip for a month, one to a page. */
    @Transactional(readOnly = true)
    public SalarySlipSheet printMonth(String period) {
        parseMonth(period);
        return sheet(slips.findForPeriod(period).stream()
                .filter(slip -> slip.getStatus() == SalarySlipStatus.ISSUED
                        || slip.getStatus() == SalarySlipStatus.PAID)
                .toList());
    }

    private SalarySlipSheet sheet(List<SalarySlip> list) {
        Long schoolId = TenantContext.require();
        School school = schools.findById(schoolId)
                .orElseThrow(() -> ResourceNotFoundException.of("School", schoolId));
        boolean rupees = "INR".equalsIgnoreCase(school.getCurrency());
        return new SalarySlipSheet(FeePrintService.letterhead(school), list.stream()
                .map(slip -> new SalarySlipSheet.Slip(toResponse(slip),
                        rupees ? IndianAmountWords.rupees(slip.getNetPay().max(BigDecimal.ZERO)) : null))
                .toList());
    }

    // =====================================================================

    private SalarySlip find(UUID slipId) {
        return slips.findByUuidWithLines(slipId)
                .orElseThrow(() -> ResourceNotFoundException.of("Salary slip", slipId));
    }

    /** @param done what is being done, as in "only a draft slip can be ..." */
    private SalarySlip draft(UUID slipId, String done) {
        SalarySlip slip = find(slipId);
        if (!slip.isDraft()) {
            throw new BusinessRuleException("Only a draft slip can be %s; this one is %s"
                    .formatted(done, slip.getStatus().name().toLowerCase()));
        }
        return slip;
    }

    private static void requireNotNegative(SalarySlip slip) {
        if (slip.getNetPay().signum() < 0) {
            throw new BusinessRuleException("The deductions are more than the pay. Remove one before issuing.");
        }
    }

    /** "2026-10" as a month; anything else is the caller's mistake, said plainly. */
    static YearMonth parseMonth(String period) {
        if (period == null || !period.matches("\\d{4}-(0[1-9]|1[0-2])")) {
            throw new BusinessRuleException("The month must look like 2026-10");
        }
        return YearMonth.parse(period);
    }

    private static String monthName(YearMonth month) {
        return month.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + month.getYear();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private SalarySlipResponse.Line toLine(SalarySlip slip, SalarySlipLine line) {
        StaffLoan loan = line.getLoan();
        return new SalarySlipResponse.Line(line.getUuid(), line.getKind(), line.getLabel(),
                Money.format(line.getAmount()),
                loan == null ? null : loan.getUuid(),
                loan == null || slip.getStatus() == SalarySlipStatus.CANCELLED
                        ? null : Money.format(ledger.balanceAfter(loan, slip).max(BigDecimal.ZERO)));
    }

    private SalarySlipResponse toResponse(SalarySlip slip) {
        Staff staff = slip.getStaff();
        return new SalarySlipResponse(
                slip.getUuid(), slip.getSlipNumber(), slip.getPayPeriod(), slip.getStatus(),
                staff.getUuid(), staff.getEmployeeNumber(), staff.fullName(), staff.getDesignation(),
                staff.getDepartment(),
                ImageUpload.apiPath("/staff/" + staff.getUuid() + "/photo", staff.getPhotoUrl()),
                slip.getDayBasis(), slip.getLatesPerDayCut(), slip.getBasisDays(),
                slip.getPresentDays(), slip.getLateDays(), slip.getHalfDays(), slip.getAbsentDays(),
                slip.getLeaveDays(), slip.getOffDays(), slip.getUnmarkedDays(), slip.getNotEmployedDays(),
                slip.getCutDays().toPlainString(),
                BigDecimal.valueOf(slip.getBasisDays()).subtract(slip.getCutDays()).toPlainString(),
                Money.format(slip.getBasicSalary()), Money.format(slip.getAttendanceCut()),
                Money.format(slip.getBonusTotal()), Money.format(slip.getDeductionTotal()),
                Money.format(slip.getNetPay()),
                Money.format(slip.getBasicSalary().add(slip.getBonusTotal())),
                Money.format(slip.getAttendanceCut().add(slip.getDeductionTotal())),
                slip.getLines().stream().map(line -> toLine(slip, line)).toList(),
                skips.findForStaffAndPeriod(staff.getId(), slip.getPayPeriod()).stream()
                        .map(skip -> new SalarySlipResponse.SkippedLoan(skip.getLoan().getUuid(),
                                skip.getLoan().getLoanNumber()))
                        .toList(),
                slip.getGeneratedAt(), slip.getIssuedAt(), slip.getPaidOn(), slip.getPaymentMethod(),
                slip.getPaymentReference(), slip.getCancelledAt(), slip.getCancelReason(),
                own.isMine(staff));
    }
}
