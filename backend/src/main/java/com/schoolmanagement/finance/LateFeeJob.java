package com.schoolmanagement.finance;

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
 * Applies late fees and marks invoices overdue, once a day for every school.
 *
 * <p>It wakes every hour but does each school's work once per <em>school</em>
 * day: schools keep their own timezone, so "the day after the due date" begins
 * at a different instant for each. The work is idempotent, so the in-memory
 * record of who has run only saves effort -- after a restart each school is
 * simply done again, which changes nothing.
 *
 * <p>Each school runs in its own transaction under its own tenant, exactly as
 * a request would, and one school's failure is logged and does not stop the
 * others.
 */
@Component
public class LateFeeJob {

    private static final Logger log = LoggerFactory.getLogger(LateFeeJob.class);

    private final SchoolRepository schools;
    private final InvoiceService invoices;
    private final SchoolClock clock;
    private final TransactionTemplate transaction;

    /** School id to the school day it was last brought up to date. */
    private final Map<Long, LocalDate> lastRun = new ConcurrentHashMap<>();
    private final SubscriptionGate subscriptionGate;

    public LateFeeJob(SchoolRepository schools, InvoiceService invoices,
                      SchoolClock clock, TransactionTemplate transaction, SubscriptionGate subscriptionGate) {
        this.subscriptionGate = subscriptionGate;
        this.schools = schools;
        this.invoices = invoices;
        this.clock = clock;
        this.transaction = transaction;
    }

    @Scheduled(cron = "${app.fees.late-fee-cron:0 5 * * * *}")
    public void runHourly() {
        List<School> active = schools.findAll().stream()
                .filter(school -> subscriptionGate.permitsWrites(school))
                .toList();
        for (School school : active) {
            LocalDate today = clock.today(school);
            if (today.equals(lastRun.get(school.getId()))) {
                continue;
            }
            try {
                runFor(school.getId(), today);
                lastRun.put(school.getId(), today);
            } catch (RuntimeException exception) {
                log.error("Late-fee run failed for school {}; it will be retried next hour",
                        school.getId(), exception);
            }
        }
    }

    /** One school, one day. Public so tests can run it without the scheduler. */
    public int runFor(Long schoolId, LocalDate today) {
        Integer updated = TenantContext.runAs(schoolId, () ->
                transaction.execute(status -> invoices.refreshOverdueStatuses(today)));
        return updated == null ? 0 : updated;
    }
}
