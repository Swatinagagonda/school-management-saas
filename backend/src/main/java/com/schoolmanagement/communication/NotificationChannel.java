package com.schoolmanagement.communication;

/**
 * A way of getting a notification to a person. The port (NOT-5).
 *
 * <p>This interface is the entire point of the ports-and-adapters arrangement
 * in this module. Everything that <em>produces</em> notifications -- notices,
 * attendance, invoicing, results -- depends on this abstraction and never on a
 * concrete channel. Adding email is then writing one class and registering it
 * as a bean; no producer, event or controller changes.
 *
 * <p>The contract is deliberately narrow:
 *
 * <ul>
 *   <li>an implementation reports which channel it is, and whether it can
 *       currently deliver;</li>
 *   <li>{@link #deliver} returns an {@link Outcome} rather than throwing, so
 *       one dead provider cannot abort a fan-out to every other channel;</li>
 *   <li>an implementation never decides <em>who</em> gets told. That is
 *       {@link AudienceResolver}'s job, and keeping the two apart is what lets
 *       either change alone.</li>
 * </ul>
 */
public interface NotificationChannel {

    /** Which channel this adapter implements. One adapter per channel. */
    DeliveryChannel channel();

    /**
     * Whether this adapter can actually deliver right now.
     *
     * <p>False for every channel that needs a provider account nobody has
     * configured. The dispatcher records a SKIPPED delivery in that case,
     * which is honest, instead of PENDING, which implies a queue that does not
     * exist.
     */
    boolean isAvailable();

    /**
     * Attempts one delivery.
     *
     * <p>Implementations must not throw for an ordinary provider failure --
     * return {@link Outcome#failed} instead. An exception here aborts the
     * whole fan-out, so a rate-limited SMS gateway would stop the in-app inbox
     * from working.
     */
    Outcome deliver(Notification notification);

    /**
     * What happened on one attempt.
     *
     * @param status            how it went
     * @param providerMessageId the provider's id for the message, when there is one
     * @param detail            why, for anything other than a plain success
     */
    record Outcome(DeliveryStatus status, String providerMessageId, String detail) {

        public static Outcome sent(String providerMessageId) {
            return new Outcome(DeliveryStatus.SENT, providerMessageId, null);
        }

        public static Outcome failed(String reason) {
            return new Outcome(DeliveryStatus.FAILED, null, reason);
        }

        public static Outcome skipped(String reason) {
            return new Outcome(DeliveryStatus.SKIPPED, null, reason);
        }
    }
}
