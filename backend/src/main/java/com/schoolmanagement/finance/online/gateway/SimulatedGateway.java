package com.schoolmanagement.finance.online.gateway;

import com.schoolmanagement.finance.online.GatewayPayment;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Test mode with no internet and no money: links point to our own simulated
 * UPI page, and "paying" there sends our webhook a message signed exactly as
 * Razorpay signs one, so the real checking path is the one exercised. For
 * development and the browser tests; the default until a school uses real
 * Razorpay keys.
 */
public class SimulatedGateway implements PaymentGateway {

    public static final String NAME = "simulated";

    /** Link id to the payment made through it, once paid. */
    private final Map<String, GatewayPayment> paid = new ConcurrentHashMap<>();

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Link create(Keys keys, LinkRequest request) {
        String id = "plink_sim_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        // The callback is the pay page; the simulated checkout sits beside it.
        return new Link(id, request.callbackUrl() + "/simulated/" + id);
    }

    /** The simulated payer paid: what the gateway would now report. */
    public GatewayPayment pay(String linkId, long amountPaise) {
        GatewayPayment payment = new GatewayPayment(
                "pay_sim_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14),
                linkId, amountPaise, "INR", "captured", "upi", Instant.now());
        paid.put(linkId, payment);
        return payment;
    }

    @Override
    public Optional<GatewayPayment> paymentFor(Keys keys, String linkId) {
        return Optional.ofNullable(paid.get(linkId));
    }

    @Override
    public void cancel(Keys keys, String linkId) {
        // Nothing to close.
    }

    @Override
    public String check(Keys keys) {
        return "Simulated gateway: no money moves. Keys are not checked.";
    }
}
