package com.schoolmanagement.finance.online;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.online.gateway.PaymentGateway;
import com.schoolmanagement.finance.online.gateway.SimulatedGateway;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * The simulated gateway's "pay" button. It does what Razorpay does when a
 * parent pays: builds a {@code payment_link.paid} event, signs it with the
 * school's webhook secret, and delivers it to the webhook -- the same code,
 * with the same checks, as a real one. Only with {@code app.payments.gateway}
 * set to {@code simulated}; refused otherwise.
 */
@Service
public class SimulatedCheckout {

    private final PaymentGateway gateway;
    private final PayLinkService payLinks;
    private final PaymentLinkAttemptRepository attempts;
    private final OnlinePaymentService onlinePayments;
    private final SchoolRepository schools;
    private final ObjectMapper json;

    public SimulatedCheckout(PaymentGateway gateway, PayLinkService payLinks, PaymentLinkAttemptRepository attempts,
                             OnlinePaymentService onlinePayments, SchoolRepository schools, ObjectMapper json) {
        this.gateway = gateway;
        this.payLinks = payLinks;
        this.attempts = attempts;
        this.onlinePayments = onlinePayments;
        this.schools = schools;
        this.json = json;
    }

    /** What the simulated checkout shows: the amount the link asks. */
    public String amount(String token, String linkId) {
        return payLinks.inSchoolOf(token, invoice -> com.schoolmanagement.finance.Money.format(
                Paise.toRupees(attempt(linkId, invoice.getId()).getAmountPaise())));
    }

    /** The simulated parent paid. */
    public OnlinePaymentService.Outcome pay(String token, String linkId) {
        if (!(gateway instanceof SimulatedGateway simulated)) {
            throw new ResourceNotFoundException("Not found");
        }
        // In the school's transaction: what the link asked, and the secret to sign with.
        record Signed(UUID school, byte[] body, String signature) {
        }
        Signed signed = payLinks.inSchoolOf(token, invoice -> {
            PaymentLinkAttempt attempt = attempt(linkId, invoice.getId());
            var payment = simulated.pay(linkId, attempt.getAmountPaise());
            Map<String, Object> event = Map.of(
                    "entity", "event",
                    "event", "payment_link.paid",
                    "payload", Map.of(
                            "payment_link", Map.of("entity", Map.of("id", linkId, "amount", attempt.getAmountPaise(),
                                    "currency", "INR", "status", "paid")),
                            "payment", Map.of("entity", Map.of("id", payment.paymentId(),
                                    "amount", payment.amountPaise(), "currency", "INR", "status", "captured",
                                    "method", "upi", "created_at", payment.paidAt().getEpochSecond()))));
            byte[] body = json.writeValueAsString(event).getBytes(StandardCharsets.UTF_8);
            String secret = payLinks.keys(payLinks.readySettings()).webhookSecret();
            UUID school = schools.findById(TenantContext.require()).orElseThrow().getUuid();
            return new Signed(school, body, WebhookSignature.sign(body, secret));
        });
        // Delivered as Razorpay would deliver it: the webhook checks it from scratch.
        return onlinePayments.webhook(signed.school(), signed.body(), signed.signature());
    }

    private PaymentLinkAttempt attempt(String linkId, Long invoiceId) {
        PaymentLinkAttempt attempt = attempts.findByGatewayLinkId(linkId)
                .orElseThrow(() -> new ResourceNotFoundException("This payment has expired"));
        if (!attempt.getInvoice().getId().equals(invoiceId)) {
            throw new ResourceNotFoundException("This payment has expired");
        }
        if (attempt.getStatus() != PaymentLinkAttempt.Status.OPEN) {
            throw new BusinessRuleException("This payment link was already used, or has closed");
        }
        return attempt;
    }
}
