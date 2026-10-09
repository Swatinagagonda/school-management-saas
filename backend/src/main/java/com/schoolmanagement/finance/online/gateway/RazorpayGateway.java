package com.schoolmanagement.finance.online.gateway;

import com.schoolmanagement.finance.online.GatewayPayment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Razorpay Payment Links, with the school's own keys (owner decision: each
 * school its own account). Test keys (rzp_test_) move no money.
 *
 * <p>The link: the amount in whole paise, INR, no part payment, UPI the only
 * method, our reference, an expiry, and Razorpay's own SMS and email off
 * (the school's alerts already tell the parent). Asked about a link, it
 * reports the captured payment made through it; this is how a payment whose
 * webhook never arrived is still found, server to server.
 *
 * <p>The key secret is sent only in the Authorization header, and never
 * logged; errors are logged by status, without bodies.
 */
public class RazorpayGateway implements PaymentGateway {

    public static final String NAME = "razorpay";

    private static final Logger log = LoggerFactory.getLogger(RazorpayGateway.class);

    private final RestClient http;

    public RazorpayGateway(RestClient.Builder builder, String baseUrl) {
        this.http = builder.baseUrl(baseUrl).build();
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Link create(Keys keys, LinkRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", request.amountPaise());
        body.put("currency", "INR");
        body.put("accept_partial", false);
        body.put("reference_id", request.referenceId());
        body.put("description", request.description());
        body.put("expire_by", request.expiresAt().getEpochSecond());
        body.put("notify", Map.of("sms", false, "email", false));
        body.put("reminder_enable", false);
        body.put("callback_url", request.callbackUrl());
        body.put("callback_method", "get");
        body.put("options", Map.of("checkout", Map.of("method", Map.of(
                "upi", true, "card", false, "netbanking", false, "wallet", false, "emi", false, "paylater", false))));

        JsonNode reply = http.post().uri("/v1/payment_links")
                .header(HttpHeaders.AUTHORIZATION, basic(keys))
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (reply == null || reply.path("id").asString("").isEmpty()) {
            throw new IllegalStateException("Razorpay did not return a payment link");
        }
        return new Link(reply.path("id").asString(), reply.path("short_url").asString());
    }

    @Override
    public Optional<GatewayPayment> paymentFor(Keys keys, String linkId) {
        JsonNode link = http.get().uri("/v1/payment_links/{id}", linkId)
                .header(HttpHeaders.AUTHORIZATION, basic(keys))
                .retrieve()
                .body(JsonNode.class);
        if (link == null) {
            return Optional.empty();
        }
        for (JsonNode p : link.path("payments")) {
            if ("captured".equalsIgnoreCase(p.path("status").asString(""))) {
                return Optional.of(new GatewayPayment(p.path("payment_id").asString(), linkId,
                        p.path("amount").asLong(), link.path("currency").asString("INR"), "captured",
                        p.path("method").asString(null),
                        Instant.ofEpochSecond(p.path("created_at").asLong(Instant.now().getEpochSecond()))));
            }
        }
        return Optional.empty();
    }

    @Override
    public void cancel(Keys keys, String linkId) {
        try {
            http.post().uri("/v1/payment_links/{id}/cancel", linkId)
                    .header(HttpHeaders.AUTHORIZATION, basic(keys))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException exception) {
            // Best effort: an expired or paid link cannot be cancelled, and
            // a payment through it is still checked against what it asked.
            log.info("Razorpay link {} not cancelled: {}", linkId, exception.getClass().getSimpleName());
        }
    }

    @Override
    public String check(Keys keys) {
        try {
            http.get().uri("/v1/payment_links?count=1")
                    .header(HttpHeaders.AUTHORIZATION, basic(keys))
                    .retrieve()
                    .toBodilessEntity();
            return keys.keyId().startsWith("rzp_live_")
                    ? "Razorpay accepted the live keys."
                    : "Razorpay accepted the test keys. No money moves in test mode.";
        } catch (RestClientException exception) {
            return "Razorpay refused the keys, or could not be reached.";
        }
    }

    private static String basic(Keys keys) {
        return "Basic " + Base64.getEncoder().encodeToString(
                (keys.keyId() + ":" + keys.keySecret()).getBytes(StandardCharsets.UTF_8));
    }
}
