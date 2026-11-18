package com.schoolmanagement.finance.online;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.subscription.SubscriptionGate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every ten minutes, for every school that may write: links opened but not
 * confirmed after 30 minutes are asked about, server to server, so a payment
 * whose webhook was lost still becomes a receipt or a Refund due. Off in the
 * test profile with the rest of scheduling.
 */
@Component
public class OnlinePaymentJob {

    private static final Logger log = LoggerFactory.getLogger(OnlinePaymentJob.class);

    private final SchoolRepository schools;
    private final SubscriptionGate subscriptionGate;
    private final OnlinePaymentService payments;

    public OnlinePaymentJob(SchoolRepository schools, OnlinePaymentService payments, SubscriptionGate subscriptionGate) {
        this.subscriptionGate = subscriptionGate;
        this.schools = schools;
        this.payments = payments;
    }

    @Scheduled(cron = "${app.payments.reconcile-cron:0 */10 * * * *}")
    public void reconcile() {
        for (School school : schools.findAll()) {
            if (!subscriptionGate.permitsWrites(school)) {
                continue;
            }
            try {
                int found = payments.reconcile(school.getId());
                if (found > 0) {
                    log.info("Reconciliation found {} online payment(s) for school {}", found, school.getId());
                }
            } catch (RuntimeException exception) {
                log.error("Reconciling online payments failed for school {}", school.getId(), exception);
            }
        }
    }
}
