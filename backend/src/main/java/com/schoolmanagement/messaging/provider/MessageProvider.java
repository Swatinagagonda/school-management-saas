package com.schoolmanagement.messaging.provider;

import com.schoolmanagement.messaging.MessageChannel;

/**
 * A gateway that takes a message to a phone: one per channel. The port.
 *
 * <p>Everything that raises an alert writes an outbox row; only the sender
 * talks to a provider, and only through this. A real SMS or WhatsApp
 * provider is one class behind it, chosen by {@code app.messaging.sms.provider}
 * or {@code app.messaging.whatsapp.provider}; its keys come from environment
 * variables, never from the database or a log.
 *
 * <p>{@link #send} returns a {@link Result} rather than throwing for an
 * ordinary failure, so one refused message never stops the rest.
 */
public interface MessageProvider {

    MessageChannel channel();

    /** Recorded on each message: "test", or the provider's name. */
    String name();

    /** True for the test provider: nothing leaves the server. */
    boolean isTest();

    /**
     * @param phone E.164, "+919845012345"
     * @param text  the whole message
     */
    Result send(String phone, String text);

    /**
     * What happened.
     *
     * @param outcome           accepted, test, worth retrying, or refused for good
     * @param providerMessageId the provider's id, when it gives one
     * @param detail            why, when it was not accepted
     */
    record Result(Outcome outcome, String providerMessageId, String detail) {

        public static Result accepted(String providerMessageId) {
            return new Result(Outcome.ACCEPTED, providerMessageId, null);
        }

        public static Result test() {
            return new Result(Outcome.TEST, null, null);
        }

        /** A failure worth trying again: a timeout, a rate limit, the gateway down. */
        public static Result retryable(String why) {
            return new Result(Outcome.RETRYABLE, null, why);
        }

        /** A failure that will not change on a retry: an invalid number, a template refused. */
        public static Result refused(String why) {
            return new Result(Outcome.REFUSED, null, why);
        }
    }

    enum Outcome { ACCEPTED, TEST, RETRYABLE, REFUSED }
}
