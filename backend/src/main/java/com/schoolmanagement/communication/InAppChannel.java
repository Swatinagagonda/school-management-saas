package com.schoolmanagement.communication;

import org.springframework.stereotype.Component;

/**
 * The in-app inbox. The only channel that delivers anything today (NOT-3).
 *
 * <p>Delivery here is trivial because the {@link Notification} row <em>is</em>
 * the delivery: once it is persisted, the recipient can see it the next time
 * they open the bell. There is no network call and nothing to fail, which is
 * why this adapter is always available.
 *
 * <p>It still records a delivery row like every other channel. Special-casing
 * in-app out of the delivery table would mean the one channel that works is
 * the one channel with no audit trail, and every query about "what did we
 * actually send?" would need to remember the exception.
 */
@Component
public class InAppChannel implements NotificationChannel {

    @Override
    public DeliveryChannel channel() {
        return DeliveryChannel.IN_APP;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public Outcome deliver(Notification notification) {
        // The row was written before the dispatcher got here. Its uuid is a
        // perfectly good "provider message id" -- it is the handle by which
        // this message can be found again, which is all that field is for.
        return Outcome.sent(notification.getUuid().toString());
    }
}
