package com.schoolmanagement.messaging;

import com.schoolmanagement.communication.AudienceResolver;
import com.schoolmanagement.communication.NotificationDispatcher;
import com.schoolmanagement.communication.NotificationType;
import com.schoolmanagement.messaging.provider.MessageProvider;
import com.schoolmanagement.messaging.provider.MessageProviders;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Works through one school's queued messages: the only code that talks to a
 * provider.
 *
 * <p>In three steps, so a slow gateway never holds a database transaction
 * open: claim a batch (SENDING, one more attempt) and commit; send each, with
 * no transaction; record each outcome in its own short transaction. All of it
 * under the school's tenant, as a request would be.
 *
 * <p><strong>Daily cap.</strong> At most {@code daily_cap} messages are handed
 * to a provider in a school day. The rest are not sent -- SKIPPED, "Daily
 * limit of 500 reached" -- and the school's administrators are told once that
 * day in their inbox (owner decision). They can raise the limit and send them
 * again from the message log.
 *
 * <p><strong>Retries.</strong> A failure worth retrying goes back in the
 * queue, after 2 minutes and then 10, up to 3 attempts. A WhatsApp message that
 * finally fails, on the WhatsApp-then-SMS route, is queued again as an SMS.
 */
@Service
public class MessageSender {

    private static final Logger log = LoggerFactory.getLogger(MessageSender.class);

    static final int MAX_ATTEMPTS = 3;
    private static final int BATCH = 100;
    /** A message SENDING longer than this was left by a sender that stopped. */
    private static final Duration STUCK = Duration.ofMinutes(10);

    private final OutboxMessageRepository outbox;
    private final ParentAlertService alerts;
    private final MessageProviders providers;
    private final MessagingSettingsRepository settingsRepository;
    private final AudienceResolver audiences;
    private final NotificationDispatcher dispatcher;
    private final SchoolClock clock;
    private final TransactionTemplate transaction;

    public MessageSender(OutboxMessageRepository outbox, ParentAlertService alerts, MessageProviders providers,
                         MessagingSettingsRepository settingsRepository, AudienceResolver audiences,
                         NotificationDispatcher dispatcher, SchoolClock clock, TransactionTemplate transaction) {
        this.outbox = outbox;
        this.alerts = alerts;
        this.providers = providers;
        this.settingsRepository = settingsRepository;
        this.audiences = audiences;
        this.dispatcher = dispatcher;
        this.clock = clock;
        this.transaction = transaction;
    }

    /**
     * Sends what is due for one school, until nothing is.
     *
     * @return how many messages were handed to a provider
     */
    public int sendDue(Long schoolId) {
        return TenantContext.runAs(schoolId, () -> {
            int handed = 0;
            while (true) {
                List<Claimed> batch = transaction.execute(status -> claim());
                if (batch == null || batch.isEmpty()) {
                    return handed;
                }
                for (Claimed claimed : batch) {
                    MessageProvider provider = providers.forChannel(claimed.channel());
                    MessageProvider.Result result;
                    try {
                        result = provider.send(claimed.phone(), claimed.body());
                    } catch (RuntimeException exception) {
                        // A provider that throws is a bug in it; the message is
                        // retried, and the others still go.
                        log.warn("Provider {} threw on message {}", provider.name(), claimed.id(), exception);
                        result = MessageProvider.Result.retryable(exception.getClass().getSimpleName());
                    }
                    MessageProvider.Result outcome = result;
                    transaction.executeWithoutResult(status -> record(claimed.id(), provider, outcome));
                    handed++;
                }
                if (batch.size() < BATCH) {
                    return handed;
                }
            }
        });
    }

    /** Claims the due messages, skipping those over the day's cap. */
    private List<Claimed> claim() {
        Instant now = clock.now();
        outbox.requeueStuck(now.minus(STUCK));
        MessagingSettings settings = alerts.settings();
        ZoneId zone = clock.zone();
        LocalDate today = LocalDate.ofInstant(now, zone);
        long handedToday = outbox.countHandedOverSince(today.atStartOfDay(zone).toInstant());

        List<Claimed> claimed = new ArrayList<>();
        boolean capped = false;
        for (OutboxMessage message : outbox.findDue(now, PageRequest.of(0, BATCH))) {
            if (handedToday >= settings.getDailyCap()) {
                message.skip("Daily limit of %d messages reached".formatted(settings.getDailyCap()), now);
                capped = true;
                continue;
            }
            message.claim(now);
            handedToday++;
            claimed.add(new Claimed(message.getId(), message.getChannel(), message.getPhone(), message.getBody()));
        }
        if (capped) {
            warnOnce(settings, today);
        }
        return claimed;
    }

    /** Tells the school's administrators, once a day, that the cap stopped messages. */
    private void warnOnce(MessagingSettings settings, LocalDate today) {
        if (today.equals(settings.getCapWarnedOn())) {
            return;
        }
        MessagingSettings stored = settings.getId() == null ? settingsRepository.save(settings) : settings;
        stored.setCapWarnedOn(today);
        settingsRepository.save(stored);
        dispatcher.dispatch(audiences.schoolAdmins(), new NotificationDispatcher.Message(
                NotificationType.SYSTEM,
                "Daily message limit reached",
                ("Today's limit of %d parent messages was reached, so the rest were not sent. "
                        + "They are in the message log, where you can send them again; "
                        + "the limit is in Settings, Parent alerts.").formatted(stored.getDailyCap()),
                null, null, "/messages", null));
        log.warn("School {} reached its daily message limit of {}", TenantContext.require(), stored.getDailyCap());
    }

    private void record(Long id, MessageProvider provider, MessageProvider.Result result) {
        OutboxMessage message = outbox.findById(id).orElseThrow();
        Instant now = clock.now();
        switch (result.outcome()) {
            case ACCEPTED -> message.sent(provider.name(), result.providerMessageId());
            case TEST -> message.test(provider.name());
            case RETRYABLE -> {
                if (message.getAttempts() < MAX_ATTEMPTS) {
                    MessagingSettings settings = alerts.settings();
                    Instant retryAt = QuietHours.nextAllowed(now.plus(backoff(message.getAttempts())), clock.zone(),
                            settings.getQuietFrom(), settings.getQuietUntil());
                    message.retry(provider.name(), result.detail(), retryAt);
                } else {
                    message.failed(provider.name(), result.detail());
                    fallBackToSms(message, now);
                }
            }
            case REFUSED -> {
                message.failed(provider.name(), result.detail());
                fallBackToSms(message, now);
            }
        }
    }

    /** On the WhatsApp-then-SMS route, a WhatsApp message that failed for good goes again as an SMS. */
    private void fallBackToSms(OutboxMessage failed, Instant now) {
        if (failed.getChannel() != MessageChannel.WHATSAPP) {
            return;
        }
        MessagingSettings settings = alerts.settings();
        if (settings.route(failed.getAlert()) != AlertRoute.WHATSAPP_THEN_SMS) {
            return;
        }
        String key = failed.getDedupeKey() + ":sms";
        if (outbox.existsByDedupeKey(key)) {
            return;
        }
        OutboxMessage sms = new OutboxMessage(failed.getAlert(), failed.getStudentId(), key, failed.getBody());
        sms.queue(failed.getGuardianId(), failed.getRecipientName(), failed.getPhone(), MessageChannel.SMS,
                QuietHours.nextAllowed(now, clock.zone(), settings.getQuietFrom(), settings.getQuietUntil()));
        outbox.save(sms);
    }

    static Duration backoff(int attemptsSoFar) {
        return attemptsSoFar <= 1 ? Duration.ofMinutes(2) : Duration.ofMinutes(10);
    }

    private record Claimed(Long id, MessageChannel channel, String phone, String body) {
    }
}
