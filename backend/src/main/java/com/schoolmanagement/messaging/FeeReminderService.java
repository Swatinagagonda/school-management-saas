package com.schoolmanagement.messaging;

import com.schoolmanagement.finance.Invoice;
import com.schoolmanagement.finance.InvoiceRepository;
import com.schoolmanagement.finance.StudentConcessionRepository;
import com.schoolmanagement.finance.online.PayLinkService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;

/**
 * Fee reminders, once a school day (owner decisions, 2026-10-06): one a few
 * days before the due date (3 by default); one the day after it, if unpaid;
 * then one every week (7 days), at most 3 after the due date. Never for a
 * paid, void or draft invoice.
 *
 * <p>A student exempt from late fees by an active concession gets no overdue
 * reminder unless the school switches that on; the reminder before the due
 * date still goes.
 *
 * <p>Each reminder has its own key ("fee-overdue-2:&lt;invoice&gt;"), so a run
 * repeated on the same day, or after a restart, queues nothing twice. A day
 * the job missed is caught up: the latest reminder due is sent, not every
 * one that was missed.
 */
@Service
public class FeeReminderService {

    private final InvoiceRepository invoices;
    private final StudentConcessionRepository concessions;
    private final ParentAlertService alerts;
    private final PayLinkService payLinks;

    public FeeReminderService(InvoiceRepository invoices, StudentConcessionRepository concessions,
                              ParentAlertService alerts, PayLinkService payLinks) {
        this.invoices = invoices;
        this.concessions = concessions;
        this.alerts = alerts;
        this.payLinks = payLinks;
    }

    /**
     * The current school's reminders for {@code today}.
     *
     * @return how many were queued (or recorded as skipped)
     */
    @Transactional
    public int remind(LocalDate today) {
        MessagingSettings settings = alerts.settings();
        if (!settings.isFeeRemindersEnabled()) {
            return 0;
        }
        String school = alerts.schoolName();
        Set<Long> exempt = new HashSet<>(concessions.findLateFeeExemptStudentIds(today));
        // With online payments on, each reminder carries its invoice's pay link.
        boolean payOnline = payLinks.available();
        int raised = 0;

        for (Invoice invoice : invoices.findOpenDueBy(today.plusDays(settings.getReminderDaysBefore()))) {
            LocalDate due = invoice.getDueDate();
            Long studentId = invoice.getStudent().getId();
            String student = invoice.getStudent().fullName();

            if (today.isBefore(due)) {
                if (!today.isBefore(due.minusDays(settings.getReminderDaysBefore()))) {
                    raised += alerts.raise(ParentAlert.FEE_DUE_SOON, studentId, "fee-before:" + invoice.getUuid(),
                            AlertTexts.feeDueSoon(student, invoice.getBillingPeriod(), invoice.getBalanceAmount(), due, school,
                                    payOnline ? payLinks.urlFor(invoice) : null))
                            .isPresent() ? 1 : 0;
                }
                continue;
            }
            if (!today.isAfter(due)) {
                continue;
            }
            if (exempt.contains(studentId) && !settings.isRemindLateFeeExempt()) {
                continue;
            }
            long daysLate = ChronoUnit.DAYS.between(due.plusDays(1), today);
            int reminder = (int) (daysLate / settings.getOverdueRepeatDays()) + 1;
            if (reminder > settings.getOverdueMax()) {
                continue;
            }
            raised += alerts.raise(ParentAlert.FEE_OVERDUE, studentId,
                    "fee-overdue-%d:%s".formatted(reminder, invoice.getUuid()),
                    AlertTexts.feeOverdue(student, invoice.getBillingPeriod(), invoice.getBalanceAmount(), due, school,
                            payOnline ? payLinks.urlFor(invoice) : null))
                    .isPresent() ? 1 : 0;
        }
        return raised;
    }
}
