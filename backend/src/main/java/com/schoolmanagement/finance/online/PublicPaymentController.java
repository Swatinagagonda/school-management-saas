package com.schoolmanagement.finance.online;

import com.schoolmanagement.finance.online.dto.OnlinePaymentDtos;
import com.schoolmanagement.common.error.TooManyRequestsException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

/**
 * The only payment endpoints open without signing in: the pay page a parent
 * opens from a reminder, and the gateway's webhook. Both rate-limited (owner's
 * addition). The pay page reveals no more than paying needs; the webhook acts
 * only on a correctly signed message.
 */
@RestController
@Tag(name = "Online payment (public)", description = "The parent's pay page and the gateway's webhook")
public class PublicPaymentController {

    private final PayLinkService payLinks;
    private final OnlinePaymentService onlinePayments;
    private final SimulatedCheckout simulated;
    private final PublicRateLimiter limiter;

    public PublicPaymentController(PayLinkService payLinks, OnlinePaymentService onlinePayments,
                                   SimulatedCheckout simulated, PublicRateLimiter limiter) {
        this.payLinks = payLinks;
        this.onlinePayments = onlinePayments;
        this.simulated = simulated;
        this.limiter = limiter;
    }

    @GetMapping("/api/v1/public/pay/{token}")
    @Operation(summary = "The pay page: what is owed now, or that it is paid")
    public ResponseEntity<OnlinePaymentDtos.PayPage> page(@PathVariable String token, HttpServletRequest http) {
        limit("pay-page", http.getRemoteAddr(), PublicRateLimiter.PAGE_PER_MINUTE);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(payLinks.view(token));
    }

    @PostMapping("/api/v1/public/pay/{token}/start")
    @Operation(summary = "Start paying the balance now by UPI: where to send the parent")
    public ResponseEntity<OnlinePaymentDtos.Start> start(@PathVariable String token, HttpServletRequest http) {
        limit("pay-start", http.getRemoteAddr(), PublicRateLimiter.START_PER_MINUTE);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(payLinks.start(token));
    }

    /**
     * Razorpay's webhook for one school. The body is taken as raw bytes: the
     * signature is over exactly those. A wrong signature is 400, and nothing
     * is done; a failure after a good one is 500, so Razorpay tries again.
     */
    @PostMapping("/api/v1/public/payments/razorpay/webhook/{schoolId}")
    @Operation(summary = "Razorpay's signed webhook; acts only on a correct signature")
    public ResponseEntity<Map<String, String>> webhook(@PathVariable UUID schoolId,
                                                       @RequestBody byte[] body,
                                                       @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) {
        limit("webhook", schoolId.toString(), PublicRateLimiter.WEBHOOK_PER_MINUTE);
        try {
            return ResponseEntity.ok(Map.of("outcome", onlinePayments.webhook(schoolId, body, signature).name()));
        } catch (OnlinePaymentService.Refused refused) {
            return ResponseEntity.badRequest().body(Map.of("message", refused.getMessage()));
        }
    }

    @GetMapping("/api/v1/public/pay/{token}/simulated/{linkId}")
    @Operation(summary = "Simulated gateway only: the amount its checkout asks")
    public ResponseEntity<Map<String, String>> simulatedAmount(@PathVariable String token, @PathVariable String linkId,
                                                               HttpServletRequest http) {
        limit("pay-page", http.getRemoteAddr(), PublicRateLimiter.PAGE_PER_MINUTE);
        return ResponseEntity.ok(Map.of("amount", simulated.amount(token, linkId)));
    }

    @PostMapping("/api/v1/public/pay/{token}/simulated/{linkId}/pay")
    @Operation(summary = "Simulated gateway only: pay, which delivers a signed webhook")
    public ResponseEntity<Map<String, String>> simulatedPay(@PathVariable String token, @PathVariable String linkId,
                                                            HttpServletRequest http) {
        limit("pay-start", http.getRemoteAddr(), PublicRateLimiter.START_PER_MINUTE);
        return ResponseEntity.ok(Map.of("outcome", simulated.pay(token, linkId).name()));
    }

    /**
     * Was throwing {@code ResponseStatusException}, which GlobalExceptionHandler
     * has no case for: every rate-limited caller got 500 INTERNAL_ERROR and a
     * correlation id for a fault that had not happened. Nothing caught it
     * because no test asserted 429.
     */
    private void limit(String bucket, String key, int perMinute) {
        if (!limiter.allow(bucket, key, perMinute)) {
            throw TooManyRequestsException.slowDown();
        }
    }
}
