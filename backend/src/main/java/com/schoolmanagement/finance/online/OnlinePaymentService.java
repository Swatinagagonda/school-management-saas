package com.schoolmanagement.finance.online;

import com.schoolmanagement.common.dto.PageResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.AudienceResolver;
import com.schoolmanagement.communication.NotificationDispatcher;
import com.schoolmanagement.communication.NotificationType;
import com.schoolmanagement.finance.Invoice;
import com.schoolmanagement.finance.InvoiceRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.Hibernate;
import com.schoolmanagement.finance.Money;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentRepository;
import com.schoolmanagement.finance.PaymentService;
import com.schoolmanagement.finance.dto.PaymentAllocationRequest;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.finance.online.dto.OnlinePaymentDtos;
import com.schoolmanagement.finance.online.gateway.PaymentGateway;
import com.schoolmanagement.messaging.AlertTexts;
import com.schoolmanagement.messaging.ParentAlert;
import com.schoolmanagement.messaging.ParentAlertService;
import com.schoolmanagement.people.student.StudentRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Turns a payment the gateway reports into a receipt -- or, when anything
 * about it does not check out, into Refund due. Never anything in between,
 * and never from the browser.
 *
 * <h2>Where a payment comes from</h2>
 * <ul>
 *   <li>Razorpay's webhook, accepted only when its signature (HMAC-SHA256 of
 *       the exact body, with the school's webhook secret) is right;</li>
 *   <li>Razorpay's API, asked by the server about a link opened but not
 *       confirmed after 30 minutes ({@link #reconcile}).</li>
 * </ul>
 *
 * <h2>The checks, in order</h2>
 * The payment is captured (money taken); it was made through a link this
 * school created; in rupees; for exactly the paise that link asked; and the
 * invoice still owes exactly that. All true: a normal receipt -- next number,
 * method Online, reference the gateway's payment id, received by "Online" --
 * and the parent is sent "Payment received". Any false: the whole payment is
 * kept as Refund due, with the reason, and the school's administrators are
 * told (owner decisions). Each gateway payment is handled once, however many
 * times it is reported.
 */
@Service
public class OnlinePaymentService {

    private static final Logger log = LoggerFactory.getLogger(OnlinePaymentService.class);

    /** Links opened longer ago than this, with no confirmation, are asked about. */
    static final Duration RECONCILE_AFTER = Duration.ofMinutes(30);
    private static final Duration RECONCILE_WINDOW = Duration.ofDays(3);

    private final OnlinePaymentRepository onlinePayments;
    private final PaymentLinkAttemptRepository attempts;
    private final GatewaySettingsRepository settingsRepository;
    private final PayLinkService payLinks;
    private final InvoiceRepository invoices;
    private final PaymentService paymentService;
    private final PaymentRepository paymentRepository;
    private final StudentRepository students;
    private final SchoolRepository schools;
    private final PaymentGateway gateway;
    private final SecretBox secrets;
    private final ParentAlertService alerts;
    private final AudienceResolver audiences;
    private final NotificationDispatcher dispatcher;
    private final CurrentUser currentUser;
    private final SchoolClock clock;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;

    @PersistenceContext
    private EntityManager entityManager;

    public OnlinePaymentService(OnlinePaymentRepository onlinePayments, PaymentLinkAttemptRepository attempts,
                                GatewaySettingsRepository settingsRepository, PayLinkService payLinks,
                                InvoiceRepository invoices, PaymentService paymentService,
                                PaymentRepository paymentRepository, StudentRepository students,
                                SchoolRepository schools, PaymentGateway gateway, SecretBox secrets,
                                ParentAlertService alerts, AudienceResolver audiences,
                                NotificationDispatcher dispatcher, CurrentUser currentUser, SchoolClock clock,
                                ObjectMapper json, TransactionTemplate transaction) {
        this.onlinePayments = onlinePayments;
        this.attempts = attempts;
        this.settingsRepository = settingsRepository;
        this.payLinks = payLinks;
        this.invoices = invoices;
        this.paymentService = paymentService;
        this.paymentRepository = paymentRepository;
        this.students = students;
        this.schools = schools;
        this.gateway = gateway;
        this.secrets = secrets;
        this.alerts = alerts;
        this.audiences = audiences;
        this.dispatcher = dispatcher;
        this.currentUser = currentUser;
        this.clock = clock;
        this.json = json;
        this.transaction = transaction;
    }

    /** What became of a reported payment. */
    public enum Outcome { RECORDED, REFUND_DUE, DUPLICATE, IGNORED }

    /** A webhook whose signature is wrong, or that cannot be read: refused, nothing done. */
    public static class Refused extends RuntimeException {
        public Refused(String message) {
            super(message);
        }
    }

    // ------------------------------------------------------------- webhook

    /**
     * A webhook for the school {@code schoolId} (its public id, from the URL
     * the school gave Razorpay). The signature is checked on {@code body}
     * exactly as received, before anything is read from it.
     */
    public Outcome webhook(UUID schoolId, byte[] body, String signature) {
        School school = schools.findByUuid(schoolId).orElseThrow(() -> new ResourceNotFoundException("Unknown school"));
        return TenantContext.runAs(school.getId(), () -> transaction.execute(status -> {
            GatewaySettings settings = settingsRepository.findFirstByOrderByIdAsc()
                    .filter(s -> s.getWebhookSecretEnc() != null && secrets.isConfigured())
                    .orElseThrow(() -> new Refused("Online payments are not set up for this school"));
            if (!WebhookSignature.valid(body, secrets.decrypt(settings.getWebhookSecretEnc()), signature)) {
                log.warn("Refused a payment webhook for school {}: the signature does not match", school.getId());
                throw new Refused("The signature does not match");
            }
            JsonNode event;
            try {
                event = json.readTree(body);
            } catch (RuntimeException exception) {
                throw new Refused("The message could not be read");
            }
            if (!"payment_link.paid".equals(event.path("event").asString(""))) {
                return Outcome.IGNORED;
            }
            JsonNode p = event.path("payload").path("payment").path("entity");
            JsonNode link = event.path("payload").path("payment_link").path("entity");
            String paymentId = p.path("id").asString("");
            if (paymentId.isEmpty()) {
                throw new Refused("The message names no payment");
            }
            GatewayPayment reported = new GatewayPayment(paymentId, link.path("id").asString(null),
                    p.path("amount").asLong(), p.path("currency").asString(null), p.path("status").asString(null),
                    p.path("method").asString(null),
                    Instant.ofEpochSecond(p.path("created_at").asLong(Instant.now().getEpochSecond())));
            return settle(reported, OnlinePayment.ConfirmedBy.WEBHOOK);
        }));
    }

    // -------------------------------------------------------------- settle

    /** In the payment's school and transaction: the checks, then a receipt or Refund due. */
    Outcome settle(GatewayPayment reported, OnlinePayment.ConfirmedBy confirmedBy) {
        // One delivery of a payment at a time, so the check below sees an
        // earlier delivery's record once it has committed.
        onlinePayments.lockGatewayPayment(TenantContext.require(), gateway.name(), reported.paymentId());
        if (onlinePayments.existsByGatewayAndGatewayPaymentId(gateway.name(), reported.paymentId())) {
            return Outcome.DUPLICATE;
        }
        if (!reported.captured()) {
            // No money was taken: nothing to record and nothing to refund.
            return Outcome.IGNORED;
        }
        Optional<PaymentLinkAttempt> attempt = reported.linkId() == null ? Optional.empty()
                : attempts.findByGatewayLinkId(reported.linkId());
        Invoice invoice = attempt.map(PaymentLinkAttempt::getInvoice).orElse(null);
        if (invoice != null) {
            // Paid at the counter at this very moment: wait for it, then check
            // the balance it left, so this payment is Refund due, not an error.
            invoices.lockForPaymentOn(invoice.getId());
            if (Hibernate.isInitialized(invoice)) {
                entityManager.refresh(invoice);
            }
        }
        OnlinePayment online = new OnlinePayment(gateway.name(), reported, confirmedBy,
                invoice == null ? null : invoice.getId(), invoice == null ? null : invoice.getStudent().getId());

        String problem = problem(reported, attempt.orElse(null), invoice);
        if (problem != null) {
            online.refundDue(problem);
            onlinePayments.save(online);
            attempt.ifPresent(a -> a.setStatus(PaymentLinkAttempt.Status.PAID));
            tellAdmins(online, invoice);
            log.warn("Online payment {} kept as Refund due: {}", reported.paymentId(), problem);
            return Outcome.REFUND_DUE;
        }

        BigDecimal rupees = Paise.toRupees(reported.amountPaise());
        LocalDate today = clock.today();
        LocalDate paidOn = LocalDate.ofInstant(reported.paidAt(), clock.zone());
        PaymentResponse receipt = paymentService.recordReceivedOnline(new RecordPaymentRequest(
                invoice.getStudent().getUuid(), rupees, PaymentMethod.ONLINE, "UPI " + reported.paymentId(),
                paidOn.isAfter(today) ? today : paidOn, "Paid online by UPI",
                List.of(new PaymentAllocationRequest(invoice.getUuid(), rupees))));
        online.recorded(paymentRepository.findByUuid(receipt.id()).orElseThrow().getId());
        onlinePayments.save(online);
        attempt.get().setStatus(PaymentLinkAttempt.Status.PAID);

        alerts.raise(ParentAlert.PAYMENT_RECEIVED, invoice.getStudent().getId(), "paid:" + reported.paymentId(),
                AlertTexts.paymentReceived(invoice.getStudent().fullName(), invoice.getBillingPeriod(), rupees,
                        receipt.receiptNumber(), alerts.schoolName()));
        log.info("Online payment {} recorded as receipt {}", reported.paymentId(), receipt.receiptNumber());
        return Outcome.RECORDED;
    }

    /** Why this payment cannot be a receipt, or null when it can. */
    private static String problem(GatewayPayment reported, PaymentLinkAttempt attempt, Invoice invoice) {
        if (attempt == null) {
            return "Paid through a link this school did not create";
        }
        if (!"INR".equalsIgnoreCase(reported.currency())) {
            return "Paid in %s, not rupees".formatted(reported.currency());
        }
        if (reported.amountPaise() != attempt.getAmountPaise()) {
            return "Paid %s, but the link asked for %s".formatted(rupees(reported.amountPaise()),
                    rupees(attempt.getAmountPaise()));
        }
        if (!invoice.getStatus().acceptsPayment() || invoice.getBalanceAmount().signum() <= 0) {
            return "The fee bill was already paid, or closed, when this payment arrived";
        }
        if (Paise.of(invoice.getBalanceAmount()) != reported.amountPaise()) {
            return "The fee bill now owes %s, not the %s paid".formatted(
                    "Rs " + Money.format(invoice.getBalanceAmount()), rupees(reported.amountPaise()));
        }
        return null;
    }

    private static String rupees(long paise) {
        return "Rs " + Money.format(Paise.toRupees(paise));
    }

    private void tellAdmins(OnlinePayment online, Invoice invoice) {
        String whose = invoice == null ? "an unknown fee bill"
                : "%s, %s".formatted(invoice.getStudent().fullName(), invoice.getInvoiceNumber());
        dispatcher.dispatch(audiences.schoolAdmins(), new NotificationDispatcher.Message(
                NotificationType.SYSTEM,
                "Online payment needs a refund",
                "%s was paid online for %s, but it could not be recorded: %s. Refund it in Razorpay, then mark it refunded."
                        .formatted(rupees(online.getAmountPaise()), whose, online.getReason()),
                null, null, "/settings/online-payments", null));
    }

    // ------------------------------------------------------- reconciliation

    /**
     * One school: links opened over 30 minutes ago with no confirmation are
     * asked about, server to server. Paid: settled as a webhook would be.
     * Expired an hour ago with nothing paid: closed.
     *
     * @return how many payments this found
     */
    public int reconcile(Long schoolId) {
        return reconcile(schoolId, Instant.now());
    }

    /** As {@link #reconcile(Long)}, as if it were {@code now}: for tests. */
    int reconcile(Long schoolId, Instant now) {
        return TenantContext.runAs(schoolId, () -> {
            List<String> links = transaction.execute(status -> {
                boolean set = settingsRepository.findFirstByOrderByIdAsc()
                        .filter(s -> secrets.isConfigured() && s.getKeySecretEnc() != null && s.getWebhookSecretEnc() != null)
                        .isPresent();
                return set ? attempts.findUnconfirmed(now.minus(RECONCILE_AFTER), now.minus(RECONCILE_WINDOW)).stream()
                        .map(PaymentLinkAttempt::getGatewayLinkId).toList() : List.<String>of();
            });
            int found = 0;
            // Each link in its own transaction: one that fails to record is
            // retried next time, and does not undo the others.
            for (String linkId : links == null ? List.<String>of() : links) {
                try {
                    Outcome outcome = transaction.execute(status -> reconcileOne(linkId, now));
                    if (outcome == Outcome.RECORDED || outcome == Outcome.REFUND_DUE) {
                        found++;
                    }
                } catch (RuntimeException exception) {
                    log.warn("Could not reconcile link {}: {}", linkId, exception.getClass().getSimpleName());
                }
            }
            return found;
        });
    }

    private Outcome reconcileOne(String linkId, Instant now) {
        PaymentLinkAttempt attempt = attempts.findByGatewayLinkId(linkId).orElseThrow();
        if (attempt.getStatus() != PaymentLinkAttempt.Status.OPEN) {
            return Outcome.DUPLICATE;
        }
        PaymentGateway.Keys keys = payLinks.keys(settingsRepository.findFirstByOrderByIdAsc().orElseThrow());
        Optional<GatewayPayment> paid = gateway.paymentFor(keys, linkId);
        if (paid.isPresent()) {
            return settle(paid.get(), OnlinePayment.ConfirmedBy.GATEWAY_API);
        }
        if (attempt.getExpiresAt().isBefore(now.minus(Duration.ofHours(1)))) {
            attempt.setStatus(PaymentLinkAttempt.Status.EXPIRED);
        }
        return Outcome.IGNORED;
    }

    // ---------------------------------------------------- the school's list

    @Transactional(readOnly = true)
    public PageResponse<OnlinePaymentDtos.Entry> list(OnlinePayment.Status status, int page, int size) {
        var rows = onlinePayments.search(status, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        return PageResponse.from(rows, this::entry);
    }

    @Transactional(readOnly = true)
    public long refundsDue() {
        return onlinePayments.countByStatus(OnlinePayment.Status.REFUND_DUE);
    }

    /** A Refund due, refunded in the gateway's dashboard: recorded with how. */
    @Transactional
    public OnlinePaymentDtos.Entry markRefunded(UUID id, String note) {
        OnlinePayment online = onlinePayments.findByUuid(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Online payment", id));
        if (online.getStatus() != OnlinePayment.Status.REFUND_DUE) {
            throw new BusinessRuleException("Only a payment marked Refund due can be marked refunded");
        }
        online.refunded(note.trim(), currentUser.id(), Instant.now());
        return entry(onlinePayments.save(online));
    }

    private OnlinePaymentDtos.Entry entry(OnlinePayment p) {
        String student = p.getStudentId() == null ? null
                : students.findById(p.getStudentId()).map(s -> s.fullName()).orElse(null);
        String invoice = p.getInvoiceId() == null ? null
                : invoices.findById(p.getInvoiceId()).map(Invoice::getInvoiceNumber).orElse(null);
        String receipt = p.getPaymentId() == null ? null
                : paymentRepository.findById(p.getPaymentId()).map(x -> x.getReceiptNumber()).orElse(null);
        return new OnlinePaymentDtos.Entry(p.getUuid(), p.getPaidAt(), student, invoice,
                Money.format(Paise.toRupees(p.getAmountPaise())), p.getGatewayPaymentId(), p.getStatus().name(),
                p.getReason(), receipt, p.getConfirmedBy().name(), p.getRefundNote(), p.getRefundedAt());
    }
}
