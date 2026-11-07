package com.schoolmanagement.messaging;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.subscription.SubscriptionGate;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The two clocks of parent alerts, for every school that may write:
 *
 * <ul>
 *   <li>every minute, send what is queued and due;</li>
 *   <li>every hour, raise each school's fee reminders once per school day,
 *       as the late-fee job does. Reminders raised overnight wait for the end
 *       of quiet hours.</li>
 * </ul>
 *
 * <p>One school's failure is logged and does not stop the others. Off in the
 * test profile with the rest of scheduling; tests call the services directly.
 */
@Component
public class MessagingJob {

    private static final Logger log = LoggerFactory.getLogger(MessagingJob.class);

    private final SchoolRepository schools;
    private final MessageSender sender;
    private final FeeReminderService reminders;
    private final SchoolClock clock;
    private final TransactionTemplate transaction;

    /** School id to the school day its reminders were last raised. */
    private final Map<Long, LocalDate> remindedOn = new ConcurrentHashMap<>();
    private final SubscriptionGate subscriptionGate;

    public MessagingJob(SchoolRepository schools, MessageSender sender, FeeReminderService reminders,
                        SchoolClock clock, TransactionTemplate transaction, SubscriptionGate subscriptionGate) {
        this.subscriptionGate = subscriptionGate;
        this.schools = schools;
        this.sender = sender;
        this.reminders = reminders;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Scheduled(cron = "${app.messaging.send-cron:30 * * * * *}")
    public void sendEveryMinute() {
        for (School school : active()) {
            try {
                sender.sendDue(school.getId());
            } catch (RuntimeException exception) {
                log.error("Sending parent messages failed for school {}; retried next minute", school.getId(), exception);
            }
        }
    }

    @Scheduled(cron = "${app.messaging.reminder-cron:0 15 * * * *}")
    public void remindHourly() {
        for (School school : active()) {
            LocalDate today = clock.today(school);
            if (today.equals(remindedOn.get(school.getId()))) {
                continue;
            }
            try {
                TenantContext.runAs(school.getId(), () -> transaction.execute(status -> reminders.remind(today)));
                remindedOn.put(school.getId(), today);
            } catch (RuntimeException exception) {
                log.error("Fee reminders failed for school {}; retried next hour", school.getId(), exception);
            }
        }
    }

    private List<School> active() {
        return schools.findAll().stream().filter(s -> subscriptionGate.permitsWrites(s)).toList();
    }
}
