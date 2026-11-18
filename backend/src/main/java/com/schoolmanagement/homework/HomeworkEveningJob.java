package com.schoolmanagement.homework;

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

import java.time.LocalTime;

/**
 * Every five minutes, for every school that may write: the evening homework message, once its time has come
 * (the service decides, and never sends twice for one day). One school's failure does not stop the others.
 * Off in the test profile with the rest of scheduling.
 */
@Component
public class HomeworkEveningJob {

    private static final Logger log = LoggerFactory.getLogger(HomeworkEveningJob.class);

    private final SchoolRepository schools;
    private final HomeworkAlertService alerts;
    private final SchoolClock clock;
    private final SubscriptionGate subscriptionGate;
    private final TransactionTemplate transaction;

    public HomeworkEveningJob(SchoolRepository schools, HomeworkAlertService alerts, SchoolClock clock,
                              TransactionTemplate transaction, SubscriptionGate subscriptionGate) {
        this.subscriptionGate = subscriptionGate;
        this.schools = schools;
        this.alerts = alerts;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Scheduled(cron = "${app.homework.evening-cron:0 */5 * * * *}")
    public void evening() {
        for (School school : schools.findAll()) {
            if (!subscriptionGate.permitsWrites(school)) {
                continue;
            }
            try {
                TenantContext.runAs(school.getId(), () -> transaction.execute(status -> {
                    LocalTime now = clock.now().atZone(clock.zone()).toLocalTime();
                    return alerts.sendEveningIfDue(clock.today(), now);
                }));
            } catch (RuntimeException exception) {
                log.error("The evening homework message failed for school {}; tried again in five minutes",
                        school.getId(), exception);
            }
        }
    }
}
