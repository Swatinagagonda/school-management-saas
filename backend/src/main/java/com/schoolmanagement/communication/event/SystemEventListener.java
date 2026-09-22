package com.schoolmanagement.communication.event;

import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.communication.AudienceResolver;
import com.schoolmanagement.communication.NoticeAudience;
import com.schoolmanagement.communication.NotificationDispatcher;
import com.schoolmanagement.communication.NotificationType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.format.DateTimeFormatter;

/**
 * Listens for things that happened and decides who should hear about them
 * (NOT-4).
 *
 * <p>This is the only class that knows both halves: that attendance produces
 * absences, and that absences concern guardians. Attendance does not import
 * the notification module and the notification module does not import
 * attendance -- they meet here, at a seam that can be deleted without either
 * side noticing.
 *
 * <h2>AFTER_COMMIT, and why it has to be</h2>
 *
 * <p>Every handler is a {@link TransactionalEventListener} bound to
 * {@link TransactionPhase#AFTER_COMMIT}. A plain {@code @EventListener} runs
 * inside the publisher's transaction, so a marks entry that failed validation
 * three lines later -- or a register save that hit a constraint -- would still
 * have told four hundred families. Notifying people about something that was
 * then rolled back is not a rare edge case; it is what happens every time a
 * save fails, and it is unfixable after the fact because you cannot un-tell
 * somebody something.
 *
 * <p>The consequence is that the publisher's transaction is already committed
 * by the time these run, so each needs {@link Propagation#REQUIRES_NEW} to
 * have a transaction of its own. Without it the writes are silently discarded:
 * Spring hands the handler a connection with no active transaction and the
 * inserts go nowhere.
 *
 * <p>Handlers run on the publishing thread, which keeps the tenant --
 * {@code TenantContext} is a {@code ThreadLocal} -- so the new transaction
 * publishes the correct {@code app.current_school} to PostgreSQL and row-level
 * security is satisfied. That is precisely what an unconsidered
 * {@code @Async} on these methods would break.
 *
 * <h2>Failures here do not fail the caller</h2>
 *
 * <p>An exception thrown after commit cannot roll anything back, and must not
 * turn a successful marks entry into a 500 for the teacher. So each handler
 * catches and logs. A lost notification is a real problem; losing the marks as
 * well would be a worse one.
 */
@Component
public class SystemEventListener {

    private static final Logger log = LoggerFactory.getLogger(SystemEventListener.class);

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy");

    private final AudienceResolver audiences;
    private final NotificationDispatcher dispatcher;

    public SystemEventListener(AudienceResolver audiences, NotificationDispatcher dispatcher) {
        this.audiences = audiences;
        this.dispatcher = dispatcher;
    }

    /** ATT-8. Addressed to the student's guardians. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStudentMarkedAbsent(SystemEvents.StudentMarkedAbsent event) {
        dispatchQuietly("absence", () -> dispatcher.dispatch(
                audiences.resolve(NoticeAudience.PARENTS),
                new NotificationDispatcher.Message(
                        NotificationType.ATTENDANCE_ABSENCE,
                        "%s was marked absent".formatted(event.studentName()),
                        "%s was recorded absent from %s on %s. Please contact the school office "
                                .formatted(event.studentName(), event.sectionName(),
                                        event.date().format(DAY))
                                + "if this is not correct.",
                        "Student", event.studentId(),
                        "/attendance?date=" + event.date())));
    }

    /** A fee run completed. Addressed to the families who now owe something. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onInvoicesGenerated(SystemEvents.InvoicesGenerated event) {
        dispatchQuietly("invoice generation", () -> dispatcher.dispatch(
                audiences.resolve(NoticeAudience.PARENTS),
                new NotificationDispatcher.Message(
                        NotificationType.INVOICE_GENERATED,
                        "Fee invoice for %s".formatted(event.periodLabel()),
                        "A fee invoice for %s is now available. "
                                .formatted(event.periodLabel())
                                + "You can view the amount due and payment details in the portal.",
                        "InvoiceRun", null,
                        // /fees/invoices, not /finance/invoices. The latter is
                        // not a route, and a notification whose link 404s is
                        // worse than one with no link at all.
                        "/fees/invoices")));
    }

    /** EXM-8. Addressed to families, once, at publication. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onResultsPublished(SystemEvents.ResultsPublished event) {
        dispatchQuietly("result publication", () -> dispatcher.dispatch(
                audiences.resolve(NoticeAudience.PARENTS),
                new NotificationDispatcher.Message(
                        NotificationType.RESULT_PUBLISHED,
                        "Results published: %s".formatted(event.examName()),
                        "Results for %s have been released and can now be viewed."
                                .formatted(event.examName()),
                        "Exam", event.examId(),
                        "/exams")));
    }

    /**
     * Runs a fan-out and swallows anything it throws.
     *
     * <p>See the class note: this runs after the caller's transaction has
     * already committed, so there is nothing left to roll back and nobody
     * sensible to propagate to.
     */
    private void dispatchQuietly(String what, Runnable fanOut) {
        try {
            fanOut.run();
        } catch (RuntimeException exception) {
            log.error("Could not send {} notifications. The originating action succeeded "
                    + "and is unaffected.", what, exception);
        }
    }
}
