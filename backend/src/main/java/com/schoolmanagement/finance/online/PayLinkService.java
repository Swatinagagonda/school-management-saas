package com.schoolmanagement.finance.online;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.finance.Invoice;
import com.schoolmanagement.finance.InvoiceRepository;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.finance.PaymentRepository;
import com.schoolmanagement.finance.online.dto.OnlinePaymentDtos;
import com.schoolmanagement.finance.online.dto.OnlinePaymentDtos.PayState;
import com.schoolmanagement.finance.online.gateway.PaymentGateway;
import com.schoolmanagement.finance.online.gateway.SimulatedGateway;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Pay links: one per invoice, "https://.../pay/&lt;token&gt;", sent in fee
 * reminders and opened from the portal.
 *
 * <p>The token is an HMAC of the invoice's id with the server's key: 128 bits,
 * unguessable, and the same every time, so every reminder carries the same
 * link and nothing secret is stored. Only its SHA-256 is kept, in
 * {@code pay_link_index}, with the school and invoice it opens; that table is
 * the one way a request with no signed-in school finds one. Everything after
 * runs under that school's tenant.
 *
 * <p>The page asks for the balance <em>now</em> (a late fee added since the
 * reminder is included), and starting a payment creates a gateway link for
 * exactly that many paise, UPI only, the whole amount, for 30 minutes.
 */
@Service
public class PayLinkService {

    static final Duration LINK_LIFETIME = Duration.ofMinutes(30);
    /** An open link is reused only with at least this long left. */
    private static final Duration REUSE_MARGIN = Duration.ofMinutes(5);

    private final SecretBox secrets;
    private final GatewaySettingsRepository settingsRepository;
    private final PaymentLinkAttemptRepository attempts;
    private final OnlinePaymentRepository onlinePayments;
    private final InvoiceRepository invoices;
    private final PaymentRepository payments;
    private final SchoolRepository schools;
    private final PaymentGateway gateway;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final String payBaseUrl;

    public PayLinkService(SecretBox secrets, GatewaySettingsRepository settingsRepository,
                          PaymentLinkAttemptRepository attempts, OnlinePaymentRepository onlinePayments,
                          InvoiceRepository invoices, PaymentRepository payments, SchoolRepository schools,
                          PaymentGateway gateway, JdbcTemplate jdbc, TransactionTemplate transaction,
                          @Value("${app.payments.pay-base-url:${FRONTEND_BASE_URL:http://localhost:5173}}") String payBaseUrl) {
        this.secrets = secrets;
        this.settingsRepository = settingsRepository;
        this.attempts = attempts;
        this.onlinePayments = onlinePayments;
        this.invoices = invoices;
        this.payments = payments;
        this.schools = schools;
        this.gateway = gateway;
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.payBaseUrl = payBaseUrl.replaceAll("/+$", "");
    }

    /** Whether the current school takes payments online now. */
    public boolean available() {
        return secrets.isConfigured() && settingsRepository.findFirstByOrderByIdAsc().map(GatewaySettings::ready).orElse(false);
    }

    /** The invoice's pay page, its token recorded so the page can find it. In the caller's tenant. */
    public String urlFor(Invoice invoice) {
        String token = secrets.token(invoice.getUuid().toString());
        // A new server key makes a new token; the old link then stops working.
        jdbc.update("INSERT INTO pay_link_index (token_hash, school_id, invoice_id) VALUES (?, ?, ?) "
                + "ON CONFLICT (invoice_id) DO UPDATE SET token_hash = EXCLUDED.token_hash", hash(token), TenantContext.require(), invoice.getId());
        return payBaseUrl + "/pay/" + token;
    }

    // ------------------------------------------------------- the public page

    /** What the pay page shows. No signed-in school: found from the token. */
    public OnlinePaymentDtos.PayPage view(String token) {
        return inSchoolOf(token, invoice -> page(invoice));
    }

    /**
     * Starts paying: a gateway link for the balance now, or the open one when
     * it asks the same amount and has time left. Older links are closed.
     */
    public OnlinePaymentDtos.Start start(String token) {
        return inSchoolOf(token, invoice -> {
            GatewaySettings settings = readySettings();
            if (!invoice.getStatus().acceptsPayment() || invoice.getBalanceAmount().signum() <= 0) {
                throw new BusinessRuleException("There is nothing to pay on this fee now.");
            }
            long paise = Paise.of(invoice.getBalanceAmount());
            Instant now = Instant.now();
            PaymentGateway.Keys keys = keys(settings);
            for (PaymentLinkAttempt open : attempts.findOpenForInvoice(invoice.getId())) {
                if (open.getAmountPaise() == paise && open.getExpiresAt().isAfter(now.plus(REUSE_MARGIN))) {
                    return new OnlinePaymentDtos.Start(open.getShortUrl());
                }
                // The amount changed (a late fee, a part paid at the counter), or
                // it is about to expire: close it. A payment through it anyway
                // is still checked against what it asked.
                gateway.cancel(keys, open.getGatewayLinkId());
                open.setStatus(PaymentLinkAttempt.Status.CANCELLED);
            }
            String back = payBaseUrl + "/pay/" + token;
            PaymentGateway.Link link = gateway.create(keys, new PaymentGateway.LinkRequest(paise,
                    reference(invoice), "%s, %s fee (%s)".formatted(invoice.getStudent().fullName(),
                    invoice.getBillingPeriod(), invoice.getInvoiceNumber()),
                    back, now.plus(LINK_LIFETIME)));
            attempts.save(new PaymentLinkAttempt(invoice, gateway.name(), link.id(), link.shortUrl(), paise,
                    now.plus(LINK_LIFETIME)));
            return new OnlinePaymentDtos.Start(link.shortUrl());
        });
    }

    private OnlinePaymentDtos.PayPage page(Invoice invoice) {
        String school = schools.findById(TenantContext.require()).map(s -> s.getName()).orElse("");
        String student = shortName(invoice.getStudent().getFirstName(), invoice.getStudent().getLastName());
        List<OnlinePayment> online = onlinePayments.findByInvoiceIdOrderByIdDesc(invoice.getId());
        OnlinePayment latest = online.isEmpty() ? null : online.getFirst();
        String receipt = latest != null && latest.getPaymentId() != null
                ? payments.findById(latest.getPaymentId()).map(p -> p.getReceiptNumber()).orElse(null)
                : null;
        String paid = latest == null ? null : Money.format(Paise.toRupees(latest.getAmountPaise()));
        boolean test = gateway instanceof SimulatedGateway
                || settingsRepository.findFirstByOrderByIdAsc().map(s -> !s.isLiveKey()).orElse(true);

        PayState state;
        if (latest != null && latest.getStatus() == OnlinePayment.Status.REFUND_DUE) {
            state = PayState.REFUND_DUE;
        } else if (invoice.getBalanceAmount().signum() <= 0 && invoice.getStatus() != com.schoolmanagement.finance.InvoiceStatus.VOID) {
            state = PayState.PAID;
        } else if (!invoice.getStatus().acceptsPayment()) {
            state = PayState.NOT_PAYABLE;
        } else if (!available()) {
            state = PayState.UNAVAILABLE;
        } else {
            state = PayState.PAYABLE;
        }
        return new OnlinePaymentDtos.PayPage(state, school, student, invoice.getBillingPeriod(),
                invoice.getInvoiceNumber(), Money.format(invoice.getBalanceAmount()), receipt, paid, test);
    }

    // ------------------------------------------------------------- helpers

    /** Runs {@code work} under the school the token belongs to, in a transaction. */
    <T> T inSchoolOf(String token, Function<Invoice, T> work) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{16,64}")) {
            throw new ResourceNotFoundException("This payment link is not valid.");
        }
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT school_id, invoice_id FROM pay_link_index WHERE token_hash = ?", hash(token));
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("This payment link is not valid.");
        }
        Long schoolId = ((Number) rows.getFirst().get("school_id")).longValue();
        Long invoiceId = ((Number) rows.getFirst().get("invoice_id")).longValue();
        return TenantContext.runAs(schoolId, () -> transaction.execute(status -> work.apply(
                invoices.findById(invoiceId).orElseThrow(() -> new ResourceNotFoundException("This payment link is not valid.")))));
    }

    GatewaySettings readySettings() {
        GatewaySettings settings = settingsRepository.findFirstByOrderByIdAsc()
                .filter(s -> secrets.isConfigured() && s.ready())
                .orElseThrow(() -> new BusinessRuleException("This school does not take payments online now."));
        return settings;
    }

    PaymentGateway.Keys keys(GatewaySettings settings) {
        return new PaymentGateway.Keys(settings.getKeyId(), secrets.decrypt(settings.getKeySecretEnc()),
                secrets.decrypt(settings.getWebhookSecretEnc()));
    }

    /** Ours, at most 40 characters: the invoice number and a few random letters. */
    private static String reference(Invoice invoice) {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 6);
        String number = invoice.getInvoiceNumber();
        return (number.length() > 32 ? number.substring(number.length() - 32) : number) + "-" + suffix;
    }

    /** "Asha R.": enough for a parent to know the page is theirs, little for anyone else. */
    static String shortName(String first, String last) {
        return last == null || last.isBlank() ? first : first + " " + last.charAt(0) + ".";
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
