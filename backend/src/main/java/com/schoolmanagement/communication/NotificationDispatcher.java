package com.schoolmanagement.communication;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns "this happened, tell these people" into rows (NOT-4, NOT-5).
 *
 * <p>The single place notifications are created. Producers call
 * {@link #dispatch}; they do not construct {@link Notification}s, do not know
 * which channels exist, and do not learn about a new one when it is added.
 *
 * <h2>This is synchronous, on purpose</h2>
 *
 * <p>The phase plan suggested {@code @Async} here. It is not used, for two
 * reasons worth stating because the reasoning would otherwise look like an
 * omission.
 *
 * <p>First, there is nothing slow to move off the request thread. The only
 * channel that delivers is the in-app inbox, and that is an INSERT. Every
 * channel with real network latency is a {@link PendingProviderChannel} that
 * returns without doing any I/O, so an executor would buy nothing at the cost
 * of a thread pool.
 *
 * <p>Second, {@code TenantContext} is a plain {@code ThreadLocal}. Handing
 * this work to another thread drops the tenant, at which point Hibernate
 * writes with no {@code school_id} and the PostgreSQL policy rejects the
 * insert. The failure mode of a careless {@code @Async} here is therefore
 * silently losing every notification. Doing it correctly means a
 * {@code TaskDecorator} that carries the tenant across, and that machinery
 * belongs in the phase that introduces a provider with latency to justify it.
 *
 * <p>Each delivery is attempted inside a try/catch for the same reason the
 * port returns an {@link NotificationChannel.Outcome} rather than throwing: a
 * badly written future adapter must not be able to take the inbox down with it.
 */
@Service
public class NotificationDispatcher {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);

    private final NotificationRepository notifications;
    private final NotificationDeliveryRepository deliveries;
    private final List<NotificationChannel> channels;

    public NotificationDispatcher(NotificationRepository notifications,
                                  NotificationDeliveryRepository deliveries,
                                  List<NotificationChannel> channels) {
        this.notifications = notifications;
        this.deliveries = deliveries;
        // Spring injects every NotificationChannel bean. Adding an adapter to
        // the context is all it takes to put it in the fan-out.
        this.channels = List.copyOf(channels);
    }

    /**
     * Creates one notification per recipient and pushes each through every
     * channel.
     *
     * @param recipients who to tell; an empty audience is a no-op, not an error
     * @param message    what to tell them
     * @return what was written, for the caller to report back
     */
    @Transactional
    public FanOut dispatch(AudienceResolver.Audience recipients, Message message) {
        if (recipients.isEmpty()) {
            log.info("Fan-out of {} reached nobody: {}",
                    message.type(), recipients.emptinessReason());
            return FanOut.nobody(recipients.emptinessReason());
        }

        Instant now = Instant.now();
        List<Notification> created = new ArrayList<>(recipients.size());

        // A set, looked up once per recipient: List.contains here would make
        // a whole-school notice quadratic in the size of the school.
        Set<Long> portalRecipients = Set.copyOf(recipients.portalUserIds());

        for (Long userId : recipients.userIds()) {
            String link = message.linkFor(portalRecipients.contains(userId));
            created.add(new Notification(userId, message.type(), message.title(), message.body())
                    .about(message.entityType(), message.entityId(), link));
        }
        // One flush for the batch. Saving inside the loop would round-trip per
        // recipient, which on a whole-school notice is the difference between
        // one statement batch and four hundred.
        notifications.saveAll(created);
        notifications.flush();

        Map<DeliveryChannel, DeliveryStatus> outcomes = new EnumMap<>(DeliveryChannel.class);
        List<NotificationDelivery> records = new ArrayList<>(created.size() * channels.size());

        for (Notification notification : created) {
            for (NotificationChannel channel : channels) {
                NotificationDelivery delivery =
                        new NotificationDelivery(notification, channel.channel());
                apply(delivery, channel, notification, now);
                records.add(delivery);
                outcomes.put(channel.channel(), delivery.getStatus());
            }
        }
        deliveries.saveAll(records);

        log.info("Fan-out of {} reached {} recipient(s) across {} channel(s): {}",
                message.type(), created.size(), channels.size(), outcomes);

        return new FanOut(created.size(), outcomes, null);
    }

    /** Runs one adapter and records what it said. */
    private void apply(NotificationDelivery delivery, NotificationChannel channel,
                       Notification notification, Instant now) {
        if (!channel.isAvailable()) {
            delivery.skipped("%s has no provider configured. Nothing was sent."
                    .formatted(channel.channel()));
            return;
        }

        try {
            NotificationChannel.Outcome outcome = channel.deliver(notification);
            switch (outcome.status()) {
                case SENT -> delivery.sent(outcome.providerMessageId(), now);
                case FAILED -> delivery.failed(outcome.detail());
                case SKIPPED -> delivery.skipped(outcome.detail());
                // The adapter is queueing it itself; leave the row PENDING.
                case PENDING -> { }
            }
        } catch (RuntimeException exception) {
            // A channel that throws is a bug in that adapter, not a reason to
            // lose the notification or abandon the other channels.
            log.warn("Channel {} threw while delivering notification {}",
                    channel.channel(), notification.getUuid(), exception);
            delivery.failed(exception.getClass().getSimpleName() + ": " + exception.getMessage());
        }
    }

    /**
     * What to tell people.
     *
     * @param type       what kind of thing this is
     * @param title      the one line shown in the inbox
     * @param body       the detail
     * @param entityType what it is about, for cleanup and deduplication
     * @param entityId   the subject's database id
     * @param link       the path a staff recipient's inbox item opens; must start with a slash
     * @param portalLink the path a portal recipient's inbox item opens, or null
     *                   to use {@code link} for everyone. A portal-only account
     *                   holds none of the staff permissions, so a staff path
     *                   would open onto a refusal for exactly those people.
     */
    public record Message(NotificationType type, String title, String body,
                          String entityType, Long entityId, String link, String portalLink) {

        public static Message of(NotificationType type, String title, String body) {
            return new Message(type, title, body, null, null, null, null);
        }

        public Message about(String entityType, Long entityId, String link, String portalLink) {
            return new Message(type, title, body, entityType, entityId, link, portalLink);
        }

        /** The link for a recipient, by where they read. */
        String linkFor(boolean portalRecipient) {
            return portalRecipient && portalLink != null ? portalLink : link;
        }
    }

    /**
     * What a fan-out actually did.
     *
     * @param recipients      how many people were told
     * @param channelOutcomes the status each channel ended on
     * @param skippedReason   why nobody was told, when nobody was
     */
    public record FanOut(int recipients,
                         Map<DeliveryChannel, DeliveryStatus> channelOutcomes,
                         String skippedReason) {

        public FanOut {
            channelOutcomes = Map.copyOf(channelOutcomes);
        }

        static FanOut nobody(String reason) {
            return new FanOut(0, Map.of(), reason);
        }
    }
}
