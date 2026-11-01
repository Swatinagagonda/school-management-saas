package com.schoolmanagement.finance;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.dto.FeeSettingsRequest;
import com.schoolmanagement.finance.dto.FeeSettingsResponse;
import com.schoolmanagement.finance.dto.InvoiceResponse;
import com.schoolmanagement.finance.dto.WaiveFineRequest;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Late fees: the school's rule, applying it, and waiving it.
 *
 * <p><strong>The fine is recomputed, never added to.</strong> Each run sets an
 * unpaid, past-due invoice's fine to exactly what the rule says for that day,
 * so running twice -- the nightly job and an accountant's button on the same
 * day -- charges nothing extra. The same property means a changed rule, or a
 * new exemption, corrects every unpaid invoice on the next run.
 *
 * <p>A fully paid invoice is never touched again, so its fine stops where it
 * was. A waived invoice stays at zero. A student holding an active concession
 * marked "exempt from late fee" is fined nothing while it lasts.
 *
 * <p>Fee status only ever affects the finance screens. Nothing here, or
 * anywhere else, stops a student being marked, graded or signing in because
 * a fee is late.
 */
@Service
public class LateFeeService {

    private static final Logger log = LoggerFactory.getLogger(LateFeeService.class);

    private final FeeSettingsRepository settingsRepository;
    private final InvoiceRepository invoiceRepository;
    private final StudentConcessionRepository concessionRepository;
    private final SchoolClock clock;
    private final CurrentUser currentUser;

    public LateFeeService(FeeSettingsRepository settingsRepository,
                          InvoiceRepository invoiceRepository,
                          StudentConcessionRepository concessionRepository,
                          SchoolClock clock,
                          CurrentUser currentUser) {
        this.settingsRepository = settingsRepository;
        this.invoiceRepository = invoiceRepository;
        this.concessionRepository = concessionRepository;
        this.clock = clock;
        this.currentUser = currentUser;
    }

    // =====================================================================
    // Settings
    // =====================================================================

    @Transactional(readOnly = true)
    public FeeSettingsResponse settings() {
        return toResponse(settingsRepository.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new));
    }

    @Transactional(readOnly = true)
    public LateFeeRule rule() {
        return settingsRepository.findFirstByOrderByIdAsc()
                .map(FeeSettings::lateFeeRule)
                .orElse(LateFeeRule.NONE);
    }

    /** The bank details and rule as stored, or blank defaults. */
    @Transactional(readOnly = true)
    public FeeSettings settingsEntity() {
        return settingsRepository.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new);
    }

    /**
     * Saves the settings and applies the new rule straight away, so the
     * accountant sees its effect without waiting for the nightly run.
     */
    @Transactional
    public FeeSettingsResponse updateSettings(FeeSettingsRequest request) {
        if (request.lateFeeMode() != LateFeeMode.NONE && request.lateFeeAmount().signum() <= 0) {
            throw new BusinessRuleException("Enter a late fee amount greater than zero, or choose no late fee");
        }

        FeeSettings settings = settingsRepository.findFirstByOrderByIdAsc().orElseGet(FeeSettings::new);
        settings.setLateFeeRule(new LateFeeRule(request.lateFeeMode(), request.lateFeeAmount(),
                request.lateFeeGraceDays(),
                request.lateFeeMode() == LateFeeMode.PER_DAY ? request.lateFeeMax() : null));
        settings.setBankName(blankToNull(request.bankName()));
        settings.setBankAccountName(blankToNull(request.bankAccountName()));
        settings.setBankAccountNumber(blankToNull(request.bankAccountNumber()));
        settings.setBankIfsc(request.bankIfsc() == null || request.bankIfsc().isBlank()
                ? null
                : request.bankIfsc().trim().toUpperCase(Locale.ROOT));
        settings.setBankBranch(blankToNull(request.bankBranch()));
        settings.setUpiId(blankToNull(request.upiId()));
        settings.setVoucherNote(blankToNull(request.voucherNote()));

        FeeSettings saved = settingsRepository.save(settings);
        int changed = apply(clock.today());
        log.info("Fee settings updated ({} late fee); {} invoice fine(s) recalculated",
                request.lateFeeMode(), changed);
        return toResponse(saved);
    }

    // =====================================================================
    // Applying
    // =====================================================================

    /**
     * Brings every unpaid, past-due invoice's fine in line with the rule as of
     * {@code asOf}. Returns how many invoices changed.
     */
    @Transactional
    public int apply(LocalDate asOf) {
        java.util.Map<Long, Invoice> candidates = new java.util.LinkedHashMap<>();
        invoiceRepository.findOverdueAsOf(asOf).forEach(i -> candidates.put(i.getId(), i));
        invoiceRepository.findUnpaidWithFine().forEach(i -> candidates.putIfAbsent(i.getId(), i));
        return applyTo(List.copyOf(candidates.values()), asOf);
    }

    /** The same, for one student -- after a concession is granted or revoked. */
    @Transactional
    public int applyForStudent(Long studentId, LocalDate asOf) {
        List<Invoice> late = invoiceRepository.findOutstandingForStudent(studentId).stream()
                .filter(invoice -> invoice.getDueDate().isBefore(asOf) || invoice.getFineAmount().signum() > 0)
                .toList();
        return applyTo(late, asOf);
    }

    @Transactional
    public int applyForStudent(Long studentId) {
        return applyForStudent(studentId, clock.today());
    }

    private int applyTo(List<Invoice> invoices, LocalDate asOf) {
        if (invoices.isEmpty()) {
            return 0;
        }
        LateFeeRule rule = rule();
        Set<Long> exempt = new HashSet<>(concessionRepository.findLateFeeExemptStudentIds(asOf));

        int changed = 0;
        for (Invoice invoice : invoices) {
            BigDecimal fine = exempt.contains(invoice.getStudent().getId())
                    ? BigDecimal.ZERO
                    : rule.fineOn(invoice.getDueDate(), asOf);
            if (invoice.applyFine(fine)) {
                invoiceRepository.save(invoice);
                changed++;
            }
        }
        return changed;
    }

    // =====================================================================
    // Waiving
    // =====================================================================

    /**
     * Clears one invoice's late fee for good.
     *
     * <p>Refused once any of the fine has been paid: clearing it would leave
     * the invoice overpaid. Reverse the payment first, which is a recorded act.
     */
    @Transactional
    public InvoiceResponse waive(UUID invoiceId, WaiveFineRequest request) {
        Invoice invoice = invoiceRepository.findByUuidWithItems(invoiceId)
                .orElseThrow(() -> ResourceNotFoundException.of("Fee bill", invoiceId));

        if (invoice.isVoided()) {
            throw new BusinessRuleException("This fee bill is void");
        }
        if (invoice.isFineWaived()) {
            throw new BusinessRuleException("The late fee on this fee bill is already waived");
        }
        if (invoice.getFineAmount().signum() == 0) {
            throw new BusinessRuleException("This fee bill has no late fee to waive");
        }
        BigDecimal principal = invoice.getGrossAmount().subtract(invoice.getDiscountAmount());
        if (invoice.getPaidAmount().compareTo(principal) > 0) {
            throw new BusinessRuleException(
                    "Part of the late fee on %s has already been paid. Reverse that payment first."
                            .formatted(invoice.getInvoiceNumber()));
        }

        BigDecimal cleared = invoice.getFineAmount();
        invoice.waiveFine(request.reason().trim(), currentUser.id());
        log.info("Waived late fee of {} on invoice {} ({})",
                cleared.toPlainString(), invoice.getInvoiceNumber(), request.reason());

        return InvoiceService.toResponse(invoiceRepository.save(invoice));
    }

    // =====================================================================
    // Mapping
    // =====================================================================

    private static FeeSettingsResponse toResponse(FeeSettings settings) {
        LateFeeRule rule = settings.lateFeeRule();
        return new FeeSettingsResponse(
                rule.mode(), Money.format(rule.amount()), rule.graceDays(),
                Money.formatNullable(rule.max()),
                settings.getBankName(), settings.getBankAccountName(),
                settings.getBankAccountNumber(), settings.getBankIfsc(),
                settings.getBankBranch(), settings.getUpiId(), settings.getVoucherNote());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
