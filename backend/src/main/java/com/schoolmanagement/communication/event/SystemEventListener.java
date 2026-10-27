package com.schoolmanagement.communication.event;

import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.communication.AudienceResolver;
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
import java.util.List;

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
 * <h2>Each event reaches its own families, and nobody else's</h2>
 *
 * <p>Every event is about particular students, and resolves through
 * {@link AudienceResolver} to those students' portal-enabled families -- never
 * to "all parents". Before the portal all three addressed every parent in the
 * school. That was harmless only while "every parent" meant nobody; the moment
 * it meant anybody, one child's absence would have told the whole school, by
 * name. The links point into the portal, because every recipient here is a
 * family and a family holds none of the staff permissions.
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

    /** The portal's home: each child's dues and latest result, together. */
    private static final String PORTAL_HOME = "/portal";

    private final AudienceResolver audiences;
    private final NotificationDispatcher dispatcher;

    public SystemEventListener(AudienceResolver audiences, NotificationDispatcher dispatcher) {
        this.audiences = audiences;
        this.dispatcher = dispatcher;
    }

    /**
     * ATT-8. Addressed to that one student's portal-enabled guardians.
     *
     * <p>Not to the student, and not to anyone else's family. The link opens
     * that child's attendance on the day in question.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStudentMarkedAbsent(SystemEvents.StudentMarkedAbsent event) {
        String link = "/portal/children/%s/attendance?date=%s"
                .formatted(event.studentUuid(), event.date());
        dispatchQuietly("absence", () -> dispatcher.dispatch(
                audiences.guardiansOf(List.of(event.studentId())),
                new NotificationDispatcher.Message(
                        NotificationType.ATTENDANCE_ABSENCE,
                        "%s was marked absent".formatted(event.studentName()),
                        "%s was recorded absent from %s on %s. Please contact the school office "
                                .formatted(event.studentName(), event.sectionName(),
                                        event.date().format(DAY))
                                + "if this is not correct.",
                        "Student", event.studentId(),
                        link, link)));
    }

    /**
     * A fee run completed. Addressed to the families billed by THIS run.
     *
     * <p>Guardians only: students do not see fees in this version. The event
     * names exactly who this run billed, so a re-run that picked up three late
     * enrolments tells three families, not everyone billed that month. The
     * link is the portal home, where a family with several children sees each
     * child's dues together.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onInvoicesGenerated(SystemEvents.InvoicesGenerated event) {
        dispatchQuietly("invoice generation", () -> dispatcher.dispatch(
                audiences.guardiansOf(event.studentIds()),
                new NotificationDispatcher.Message(
                        NotificationType.INVOICE_GENERATED,
                        "Fee invoice for %s".formatted(event.periodLabel()),
                        "A fee invoice for %s is now available. "
                                .formatted(event.periodLabel())
                                + "You can view the amount due and payment details in the portal.",
                        "InvoiceRun", null,
                        PORTAL_HOME, PORTAL_HOME)));
    }

    /**
     * EXM-8. Addressed, once, at publication, to the pupils who sat the exam
     * and their portal-enabled guardians.
     *
     * <p>"Sat" means enrolled, in the exam's session, in a class the exam has
     * a paper for. The portal home shows each child's latest result.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onResultsPublished(SystemEvents.ResultsPublished event) {
        dispatchQuietly("result publication", () -> dispatcher.dispatch(
                audiences.familiesSittingExam(event.examId()),
                new NotificationDispatcher.Message(
                        NotificationType.RESULT_PUBLISHED,
                        "Results published: %s".formatted(event.examName()),
                        "Results for %s have been released and can now be viewed."
                                .formatted(event.examName()),
                        "Exam", event.examId(),
                        PORTAL_HOME, PORTAL_HOME)));
    }

    /**
     * A mark on a published exam was corrected. Told to exactly those who were
     * told at publication -- the student's own login and their portal-enabled
     * guardians ({@link AudienceResolver#familiesOf}, the rule
     * {@code familiesSittingExam} applies to every student) -- for this one
     * student. The message names the paper, not the marks.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onResultCorrected(SystemEvents.ResultCorrected event) {
        dispatchQuietly("result correction", () -> dispatcher.dispatch(
                audiences.familiesOf(java.util.List.of(event.studentId())),
                new NotificationDispatcher.Message(
                        NotificationType.RESULT_CORRECTED,
                        "Result updated: %s".formatted(event.examName()),
                        "A mark in %s was corrected. The updated result is in the portal."
                                .formatted(event.subjectName()),
                        "Exam", event.examId(),
                        PORTAL_HOME, PORTAL_HOME)));
    }

    // =====================================================================
    // Leave: staff screens, so staff links.
    // =====================================================================

    /** Someone asked for leave: the principals (or admins) who decide. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStaffLeaveRequested(SystemEvents.StaffLeaveRequested event) {
        String link = "/leave/requests?open=" + event.leaveUuid();
        dispatchQuietly("leave request", () -> dispatcher.dispatch(
                audiences.leaveDeciders(event.requesterUserId()),
                new NotificationDispatcher.Message(
                        NotificationType.LEAVE,
                        "%s asked for leave".formatted(event.staffName()),
                        "%s leave, %s. Approve or reject it from the dashboard."
                                .formatted(event.leaveType(), event.dates()),
                        "LeaveRequest", event.leaveId(), link, null)));
    }

    /** Their leave was decided: the person who asked. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStaffLeaveDecided(SystemEvents.StaffLeaveDecided event) {
        String title = event.approved() ? "Your leave was approved" : "Your leave was not approved";
        String body = event.approved()
                ? "Your leave for %s is approved.".formatted(event.dates())
                : "Your leave for %s was not approved: %s".formatted(event.dates(), event.note());
        dispatchQuietly("leave decision", () -> dispatcher.dispatch(
                audiences.staffUser(event.requesterUserId()),
                new NotificationDispatcher.Message(NotificationType.LEAVE, title, body,
                        "LeaveRequest", event.leaveId(), "/leave/mine", null)));
    }

    /** A parent asked for a child's leave: the class teacher, or the principal while they are away. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStudentLeaveRequested(SystemEvents.StudentLeaveRequested event) {
        String link = "/leave/requests?tab=students&open=" + event.leaveUuid();
        dispatchQuietly("student leave request", () -> dispatcher.dispatch(
                event.classTeacherUserId() != null
                        ? audiences.staffUser(event.classTeacherUserId())
                        : audiences.leaveDeciders(null),
                new NotificationDispatcher.Message(
                        NotificationType.LEAVE,
                        "Leave asked for %s (%s)".formatted(event.studentName(), event.className()),
                        "%s leave, %s. Approve or reject it from the dashboard."
                                .formatted(event.leaveType(), event.dates()),
                        "LeaveRequest", event.leaveId(), link, null)));
    }

    /** A child's leave was decided: the parent who asked. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStudentLeaveDecided(SystemEvents.StudentLeaveDecided event) {
        String link = "/portal/children/%s/leave".formatted(event.studentUuid());
        String title = event.approved()
                ? "Leave approved for %s".formatted(event.studentName())
                : "Leave not approved for %s".formatted(event.studentName());
        String body = event.approved()
                ? "%s's leave for %s is approved.".formatted(event.studentName(), event.dates())
                : "%s's leave for %s was not approved: %s".formatted(event.studentName(), event.dates(), event.note());
        dispatchQuietly("student leave decision", () -> dispatcher.dispatch(
                audiences.portalUser(event.parentUserId()),
                new NotificationDispatcher.Message(NotificationType.LEAVE, title, body,
                        "LeaveRequest", event.leaveId(), link, link)));
    }

    /** Approved leave was called off: whoever approved it. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onLeaveCancelled(SystemEvents.LeaveCancelled event) {
        String link = (event.student() ? "/leave/requests?tab=students&open=" : "/leave/requests?open=") + event.leaveUuid();
        dispatchQuietly("leave cancellation", () -> dispatcher.dispatch(
                audiences.staffUser(event.approverUserId()),
                new NotificationDispatcher.Message(NotificationType.LEAVE,
                        "%s: leave called off".formatted(event.name()),
                        "The approved leave for %s is cancelled. The days not yet taken are no longer leave."
                                .formatted(event.dates()),
                        "LeaveRequest", event.leaveId(), link, null)));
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
