package com.schoolmanagement.communication;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A channel that is specified but has no provider yet (NOT-5, NOT-6, NOT-7).
 *
 * <p>Email, SMS and WhatsApp are all in this state: the product needs them,
 * the schema models them, and there is no provider account to send through.
 * Rather than leave the port with one implementation and pretend the
 * abstraction is proven, each is registered as one of these.
 *
 * <p>It logs what <em>would</em> have been sent and reports
 * {@link DeliveryStatus#SKIPPED}. It deliberately does not report SENT. A
 * delivery table claiming four hundred SMS messages went out when no gateway
 * was ever contacted is worse than no delivery table: someone would trust it,
 * and the first they would hear otherwise is a parent asking why they were
 * never told their child was absent.
 *
 * <p>Replacing one of these is the smallest change this design allows: write
 * a real adapter for the channel, register it instead, and every producer
 * starts reaching people through it without being touched.
 */
public class PendingProviderChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger(PendingProviderChannel.class);

    private final DeliveryChannel channel;

    public PendingProviderChannel(DeliveryChannel channel) {
        this.channel = channel;
    }

    @Override
    public DeliveryChannel channel() {
        return channel;
    }

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public Outcome deliver(Notification notification) {
        // DEBUG, not INFO: this fires once per recipient per channel, so at
        // INFO a single whole-school notice would write three log lines per
        // family and bury everything else.
        log.debug("{} not configured; would have sent \"{}\" to user {}",
                channel, notification.getTitle(), notification.getUserId());

        return Outcome.skipped(
                "%s has no provider configured. Nothing was sent.".formatted(channel));
    }
}
