package com.schoolmanagement.finance.online.gateway;

import com.schoolmanagement.finance.online.GatewayPayment;

import java.time.Instant;
import java.util.Optional;

/**
 * A payment gateway: creates a link the parent pays through, and answers what
 * became of one. The port; chosen by {@code app.payments.gateway}
 * ({@code simulated} or {@code razorpay}). Confirmation of a payment comes
 * from the gateway's signed webhook, checked by the caller, or from
 * {@link #paymentFor}, asked server to server -- never from the browser.
 */
public interface PaymentGateway {

    /** "simulated" or "razorpay"; recorded on every link and payment. */
    String name();

    /**
     * A link for exactly {@code amountPaise}, UPI only, the whole amount at
     * once, expiring at {@code expiresAt}.
     */
    Link create(Keys keys, LinkRequest request);

    /** The captured payment made through this link, if there is one. */
    Optional<GatewayPayment> paymentFor(Keys keys, String linkId);

    /** Best effort: a link no longer needed (the amount changed) is closed. */
    void cancel(Keys keys, String linkId);

    /** Whether the keys are accepted, in words for the settings page. */
    String check(Keys keys);

    /** A school's keys, decrypted for the length of one call. */
    record Keys(String keyId, String keySecret, String webhookSecret) {
    }

    /**
     * @param referenceId ours, to find the link again (at most 40 characters)
     * @param callbackUrl where the parent's browser returns; it is told
     *                    nothing it can be trusted for
     */
    record LinkRequest(long amountPaise, String referenceId, String description, String callbackUrl,
                       Instant expiresAt) {
    }

    record Link(String id, String shortUrl) {
    }
}
