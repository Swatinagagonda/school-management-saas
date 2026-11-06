package com.schoolmanagement.homework;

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

/**
 * The portal inbox side of homework messages: the students' own logins and their portal-enabled guardians.
 * After commit and on its own, as the other inbox messages are, so a failure here never undoes the sending.
 */
@Component
public class HomeworkInboxListener {

    private static final Logger log = LoggerFactory.getLogger(HomeworkInboxListener.class);

    private final AudienceResolver audiences;
    private final NotificationDispatcher dispatcher;

    public HomeworkInboxListener(AudienceResolver audiences, NotificationDispatcher dispatcher) {
        this.audiences = audiences;
        this.dispatcher = dispatcher;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onHomework(HomeworkInboxEvent event) {
        try {
            dispatcher.dispatch(audiences.familiesOf(event.studentIds()), new NotificationDispatcher.Message(
                    NotificationType.HOMEWORK, event.title(), event.body(), "Homework", null, "/portal", "/portal"));
        } catch (RuntimeException exception) {
            log.error("Could not put homework in families' inboxes. The sending itself succeeded.", exception);
        }
    }
}
