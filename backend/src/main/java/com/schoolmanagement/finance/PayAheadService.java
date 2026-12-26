package com.schoolmanagement.finance;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.finance.dto.GenerateInvoicesResponse;
import com.schoolmanagement.finance.dto.PayAheadPreview;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

/**
 * Paying ahead at the counter (owner, 2026-12-26): a family pays this term, the whole school year, or simply more
 * than is due now. The later months' fee bills are made first, with the monthly run's own rules, and the payment
 * then settles the oldest bills first. Every rupee goes to a bill: nothing is kept as loose credit. Within the
 * current school year only.
 *
 * <p>The preview makes the bills inside a transaction that is always rolled back, so the totals come from the very
 * rules that will make them; no bill, number or notice survives it (notices go out only after a commit).
 */
@Service
public class PayAheadService {

    /** More months than any school year has, so a bad loop cannot run on. */
    private static final int MAX_MONTHS = 24;

    private final InvoiceService invoices;
    private final PaymentService payments;
    private final InvoiceRepository invoiceRepository;
    private final StudentRepository students;
    private final TransactionTemplate transactions;

    public PayAheadService(InvoiceService invoices, PaymentService payments, InvoiceRepository invoiceRepository,
                           StudentRepository students, PlatformTransactionManager transactionManager) {
        this.invoices = invoices;
        this.payments = payments;
        this.invoiceRepository = invoiceRepository;
        this.students = students;
        // Its own transaction, always rolled back: never joins (and so never spoils) a caller's transaction.
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Up to {@code until} ("2027-03"), or, without it, until {@code amount} is covered. Nothing is saved. */
    public PayAheadPreview preview(UUID studentId, String until, BigDecimal amount) {
        return transactions.execute(status -> {
            status.setRollbackOnly();
            return billAhead(studentId, until, amount);
        });
    }

    /** Makes the bills ahead, then records the payment against them, oldest first; all or nothing. */
    @Transactional
    public PaymentResponse record(RecordPaymentRequest request, String until) {
        billAhead(request.studentId(), until, request.amount());
        return payments.record(request);
    }

    private PayAheadPreview billAhead(UUID studentId, String until, BigDecimal amount) {
        if (until == null && amount == null) {
            throw new BusinessRuleException("Say how far ahead to pay: a month, or an amount.");
        }
        YearMonth stop = until == null ? null : parseMonth(until);
        Long id = students.findByUuid(studentId)
                .orElseThrow(() -> ResourceNotFoundException.of("Student", studentId)).getId();
        String from = null;
        String to = null;
        int made = 0;
        boolean yearCovered = false;
        for (int i = 0; i < MAX_MONTHS; i++) {
            if (stop == null && owed(id).compareTo(amount) >= 0) {
                break;
            }
            YearMonth latest = invoices.latestBilledMonth(studentId);
            if (stop != null && latest != null && !latest.isBefore(stop)) {
                break;
            }
            GenerateInvoicesResponse next = invoices.generateNext(studentId);
            if (next.generated() == 0) {
                if (next.skippedNoStructure() > 0) {
                    // No fee list for the class: said by the monthly run's own warning.
                    throw new BusinessRuleException(next.warnings().getFirst());
                }
                yearCovered = true;
                break;
            }
            if (from == null) {
                from = next.billingPeriod();
            }
            to = next.billingPeriod();
            made++;
        }
        return new PayAheadPreview(from, to, made, Money.format(owed(id)), yearCovered);
    }

    private BigDecimal owed(Long studentId) {
        return invoiceRepository.findOutstandingForStudent(studentId).stream()
                .map(Invoice::getBalanceAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static YearMonth parseMonth(String month) {
        try {
            return YearMonth.parse(month);
        } catch (java.time.format.DateTimeParseException bad) {
            throw new BusinessRuleException("A month must look like 2027-03.");
        }
    }
}
