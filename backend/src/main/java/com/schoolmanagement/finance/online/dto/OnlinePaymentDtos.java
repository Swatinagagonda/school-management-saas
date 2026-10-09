package com.schoolmanagement.finance.online.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/** Online fee payment: the public pay page, the school's settings, the payments. */
public final class OnlinePaymentDtos {

    private OnlinePaymentDtos() {
    }

    /** What the pay page may say on a link nobody signed in to open. */
    public enum PayState {
        /** Something to pay now. */
        PAYABLE,
        /** Nothing owed: paid, here or at the counter. */
        PAID,
        /** Money reached the school but could not be matched; the school will refund it. */
        REFUND_DUE,
        /** Void, draft, or not this school's to take online now. */
        NOT_PAYABLE,
        /** The school does not take payments online. */
        UNAVAILABLE
    }

    /**
     * The pay page: no more about the family than paying needs.
     *
     * @param studentName shortened: "Asha R."
     * @param receiptNumber the latest online receipt for this invoice, once paid online
     * @param testMode no real money moves
     */
    public record PayPage(PayState state, String schoolName, String studentName, String billingPeriod,
                          String invoiceNumber, String amountDue, String receiptNumber, String paidAmount,
                          boolean testMode) {
    }

    /** Where to send the parent to pay. */
    public record Start(String redirectUrl) {
    }

    /**
     * The school's settings, as the screen shows them: secrets never, only
     * whether each is set and its last four characters.
     */
    public record Settings(boolean available, String gateway, boolean enabled, boolean liveAllowed,
                           String keyId, boolean keySecretSet, String keySecretEnding,
                           boolean webhookSecretSet, String webhookUrl, boolean ready, boolean liveKey) {
    }

    /** Changing the settings. A blank secret leaves the stored one as it is. */
    public record UpdateSettings(boolean enabled, boolean liveAllowed,
                                 @Size(max = 60) String keyId,
                                 @Size(max = 200) String keySecret,
                                 @Size(max = 200) String webhookSecret) {
    }

    public record Check(String message) {
    }

    /** One payment the gateway reported. */
    public record Entry(UUID id, Instant paidAt, String studentName, String invoiceNumber, String amount,
                        String gatewayPaymentId, String status, String reason, String receiptNumber,
                        String confirmedBy, String refundNote, Instant refundedAt) {
    }

    public record MarkRefunded(@NotBlank(message = "Say how it was refunded") @Size(min = 5, max = 500) String note) {
    }

    /** For the portal: whether to offer Pay now. */
    public record Availability(boolean enabled) {
    }

    /** For the portal: the pay page for one invoice. */
    public record PayLink(String url) {
    }
}
