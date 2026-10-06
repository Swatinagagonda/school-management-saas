package com.schoolmanagement.messaging;

import com.schoolmanagement.common.event.SystemEvents;
import com.schoolmanagement.communication.AudienceRepository;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.people.student.StudentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Raises the absence and results alerts from the events that already tell the
 * in-app inbox. As {@code SystemEventListener}: only once the register or the
 * publication has COMMITTED, in a transaction of its own, on the same thread
 * (so the tenant holds), and never failing the action that caused it.
 *
 * <p>This only queues: the message goes out from {@link MessageSender}.
 */
@Component
public class ParentAlertListener {

    private static final Logger log = LoggerFactory.getLogger(ParentAlertListener.class);

    private final ParentAlertService alerts;
    private final AudienceRepository audiences;
    private final StudentRepository students;

    public ParentAlertListener(ParentAlertService alerts, AudienceRepository audiences, StudentRepository students) {
        this.alerts = alerts;
        this.audiences = audiences;
        this.students = students;
    }

    /**
     * Once per child per day: marked absent, present, then absent again is
     * one message. Raised only when the school tells guardians about absences
     * at all (the event is not published otherwise) and has this alert on.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onStudentMarkedAbsent(SystemEvents.StudentMarkedAbsent event) {
        quietly("absence", () -> alerts.raise(ParentAlert.ABSENCE, event.studentId(),
                "absence:%d:%s".formatted(event.studentId(), event.date()),
                AlertTexts.absence(event.studentName(), event.sectionName(), event.date(), alerts.schoolName())));
    }

    /** Once per child per exam, to each child who sat it. No marks in the message. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onResultsPublished(SystemEvents.ResultsPublished event) {
        quietly("results", () -> {
            String school = alerts.schoolName();
            for (Student student : students.findAllById(audiences.findStudentIdsSittingExam(event.examId()))) {
                alerts.raise(ParentAlert.RESULTS_PUBLISHED, student.getId(),
                        "results:%d:%d".formatted(event.examId(), student.getId()),
                        AlertTexts.resultsPublished(student.fullName(), event.examName(), school));
            }
        });
    }

    private void quietly(String what, Runnable raise) {
        try {
            raise.run();
        } catch (RuntimeException exception) {
            log.error("Could not queue {} alerts for parents. The originating action succeeded.", what, exception);
        }
    }
}
