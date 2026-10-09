package com.schoolmanagement.finance.online;

import java.time.Instant;

/**
 * A payment as the gateway reports it -- in its signed webhook, or from its
 * API asked by the server. Never as the browser reports it.
 *
 * @param paymentId   the gateway's payment id ("pay_...")
 * @param linkId      the payment link it was made through ("plink_..."), or null
 * @param amountPaise whole paise
 * @param currency    "INR"
 * @param status      the gateway's word: "captured" is money taken
 * @param method      "upi", "card"...
 */
public record GatewayPayment(String paymentId, String linkId, long amountPaise, String currency, String status,
                             String method, Instant paidAt) {

    /** Money has been taken from the payer. */
    public boolean captured() {
        return "captured".equalsIgnoreCase(status);
    }
}
