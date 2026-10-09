package com.schoolmanagement.finance.online;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.communication.NotificationRepository;
import com.schoolmanagement.communication.NotificationType;
import com.schoolmanagement.finance.FeeFrequency;
import com.schoolmanagement.finance.FeeHeadType;
import com.schoolmanagement.finance.FeeSetupService;
import com.schoolmanagement.finance.InvoiceRepository;
import com.schoolmanagement.finance.InvoiceService;
import com.schoolmanagement.finance.InvoiceStatus;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentService;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.finance.online.dto.OnlinePaymentDtos;
import com.schoolmanagement.finance.online.dto.OnlinePaymentDtos.PayState;
import com.schoolmanagement.finance.online.gateway.PaymentGateway;
import com.schoolmanagement.finance.online.gateway.SimulatedGateway;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.messaging.FeeReminderService;
import com.schoolmanagement.messaging.OutboxMessageRepository;
import com.schoolmanagement.messaging.ParentAlert;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentService;
import com.schoolmanagement.people.student.dto.StudentDetail;
import com.schoolmanagement.people.student.dto.StudentRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolClock;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.platform.session.AcademicSessionRepository;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Online fee payment by UPI (STEP 2C-b), through the simulated gateway, whose
 * webhook is signed exactly as Razorpay's.
 *
 * <p>Grade 5 A: Asha, billed 5,000 this month. The school's (test) keys are
 * set and online payments on. The encryption key is made fresh for this run.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Online fee payment")
class OnlinePaymentTest {

    private static final String WEBHOOK_SECRET = "whsec-test-1234";

    @DynamicPropertySource
    static void encryptionKey(DynamicPropertyRegistry registry) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        registry.add("app.payments.encryption-key", () -> Base64.getEncoder().encodeToString(key));
        registry.add("app.payments.pay-base-url", () -> "https://school.example");
    }

    @Autowired private PayLinkService payLinks;
    @Autowired private OnlinePaymentService online;
    @Autowired private OnlineSettingsService settingsService;
    @Autowired private OnlinePaymentController controller;
    @Autowired private SimulatedCheckout simulated;
    @Autowired private PaymentGateway gateway;
    @Autowired private OnlinePaymentRepository onlinePayments;
    @Autowired private PaymentLinkAttemptRepository attempts;
    @Autowired private GatewaySettingsRepository gatewaySettings;
    @Autowired private FeeReminderService reminders;
    @Autowired private OutboxMessageRepository outbox;
    @Autowired private NotificationRepository notifications;
    @Autowired private InvoiceRepository invoiceRepository;
    @Autowired private InvoiceService invoices;
    @Autowired private PaymentService payments;
    @Autowired private FeeSetupService feeSetup;
    @Autowired private AcademicStructureService academics;
    @Autowired private StudentService students;
    @Autowired private SchoolClock clock;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private AcademicSessionRepository sessionRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper json;

    private Long schoolId;
    private UUID schoolUuid;
    private LocalDate today;
    private ClassResponse grade5;
    private StudentDetail asha;
    private InvoiceSummary invoice;

    @BeforeEach
    void setUp() {
        schoolId = newSchool("Online");
        schoolUuid = transactionTemplate.execute(s -> schoolRepository.findById(schoolId).orElseThrow().getUuid());
        signInAs(schoolId, "SCHOOL_ADMIN");
        today = as(() -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        as(() -> sessionRepository.save(new AcademicSession("Current", start, start.plusYears(1).minusDays(1), true)));
        grade5 = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        SectionResponse fiveA = as(() -> academics.createSection(grade5.id(), new SectionRequest("A", 40, null)));
        asha = as(() -> students.admit(new StudentRequest("Asha", "Rao", LocalDate.of(2015, 1, 1), Gender.FEMALE,
                today.minusMonths(1), null, null, null, null, null, null, null, null, null,
                List.of(new GuardianRequest("Lata", "Rao", "98450 00001", null, null, null, null,
                        Relationship.MOTHER, true, false, false, null)), fiveA.id(), null)));
        var tuition = as(() -> feeSetup.createHead(new FeeHeadRequest(
                "Tuition", "TUITION", FeeHeadType.RECURRING, new BigDecimal("5000.00"), false, 0)));
        as(() -> feeSetup.createStructure(new FeeStructureRequest("Grade 5 fees", grade5.id(), null,
                List.of(new FeeStructureItemRequest(tuition.id(), new BigDecimal("5000.00"), FeeFrequency.MONTHLY, 10)))));
        as(() -> invoices.generate(new GenerateInvoicesRequest(YearMonth.from(today).toString(), today, null, null)));
        invoice = as(() -> invoices.forStudent(asha.id())).getFirst();

        turnOn("rzp_test_Abc123");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // ---------------------------------------------------------- the rules

    @Test
    @DisplayName("amounts go to the gateway as whole paise: 1234.56 is 123456; a part of a paisa is refused")
    void paise() {
        assertThat(Paise.of(new BigDecimal("1234.56"))).isEqualTo(123456L);
        assertThat(Paise.of(new BigDecimal("5000"))).isEqualTo(500000L);
        assertThat(Paise.of(new BigDecimal("0.1"))).isEqualTo(10L);
        assertThat(Paise.toRupees(123456L)).isEqualByComparingTo("1234.56");
        assertThatThrownBy(() -> Paise.of(new BigDecimal("1234.567"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Paise.of(new BigDecimal("-1"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a webhook signature is the HMAC-SHA256 of the exact body: a changed byte or another secret fails")
    void signatures() {
        byte[] body = "{\"event\":\"payment_link.paid\"}".getBytes(StandardCharsets.UTF_8);
        String good = WebhookSignature.sign(body, WEBHOOK_SECRET);
        assertThat(good).hasSize(64);
        assertThat(WebhookSignature.valid(body, WEBHOOK_SECRET, good)).isTrue();
        assertThat(WebhookSignature.valid(body, WEBHOOK_SECRET, good.toUpperCase())).isTrue();
        assertThat(WebhookSignature.valid("{\"event\":\"payment_link.paid\" }".getBytes(StandardCharsets.UTF_8),
                WEBHOOK_SECRET, good)).isFalse();
        assertThat(WebhookSignature.valid(body, "another-secret", good)).isFalse();
        assertThat(WebhookSignature.valid(body, WEBHOOK_SECRET, null)).isFalse();
    }

    @Test
    @DisplayName("the public limits: so many a minute per caller, then refused until the next minute")
    void rateLimit() {
        var minute = new java.util.concurrent.atomic.AtomicLong(1_000_000L);
        PublicRateLimiter limiter = new PublicRateLimiter(new java.time.Clock() {
            public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            public java.time.Clock withZone(java.time.ZoneId zone) { return this; }
            public Instant instant() { return Instant.ofEpochMilli(minute.get()); }
        });
        for (int i = 0; i < 10; i++) {
            assertThat(limiter.allow("pay-start", "10.0.0.1", 10)).isTrue();
        }
        assertThat(limiter.allow("pay-start", "10.0.0.1", 10)).isFalse();
        assertThat(limiter.allow("pay-start", "10.0.0.2", 10)).isTrue();
        minute.addAndGet(60_000);
        assertThat(limiter.allow("pay-start", "10.0.0.1", 10)).isTrue();
    }

    // ------------------------------------------------------------ settings

    @Test
    @DisplayName("secrets are stored encrypted and never shown; live keys need Allow live payments")
    void settings() {
        OnlinePaymentDtos.Settings s = as(() -> settingsService.settings());
        assertThat(s.ready()).isTrue();
        assertThat(s.keySecretSet()).isTrue();
        assertThat(s.keySecretEnding()).isEqualTo("9999");
        assertThat(s.webhookUrl()).endsWith("/api/v1/public/payments/razorpay/webhook/" + schoolUuid);
        assertThat(s.toString()).doesNotContain("secret-key-9999").doesNotContain(WEBHOOK_SECRET);
        String stored = as(() -> gatewaySettings.findFirstByOrderByIdAsc().orElseThrow().getKeySecretEnc());
        assertThat(stored).isNotBlank().doesNotContain("secret-key-9999");

        assertThatThrownBy(() -> as(() -> settingsService.update(new OnlinePaymentDtos.UpdateSettings(
                true, false, "rzp_live_Xyz789", null, null))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("live keys");
        as(() -> settingsService.update(new OnlinePaymentDtos.UpdateSettings(true, true, "rzp_live_Xyz789", null, null)));
        assertThat(as(() -> settingsService.settings()).liveKey()).isTrue();
    }

    @Test
    @DisplayName("settings and online payments are for school admins; a teacher and an accountant are refused")
    void permissions() {
        signInAs(schoolId, "TEACHER");
        assertThatThrownBy(() -> as(() -> controller.settings())).isInstanceOf(AccessDeniedException.class);
        signInAs(schoolId, "ACCOUNTANT");
        assertThatThrownBy(() -> as(() -> controller.list(null, 0, 25))).isInstanceOf(AccessDeniedException.class);
    }

    // ---------------------------------------------------------- pay page

    @Test
    @DisplayName("the pay page: the balance now, the student shortened, and the same link every time")
    void payPage() {
        String url = as(() -> payLinks.urlFor(invoiceEntity()));
        assertThat(url).startsWith("https://school.example/pay/");
        assertThat(as(() -> payLinks.urlFor(invoiceEntity()))).isEqualTo(url);

        OnlinePaymentDtos.PayPage page = payLinks.view(token(url));
        assertThat(page.state()).isEqualTo(PayState.PAYABLE);
        assertThat(page.studentName()).isEqualTo("Asha R.");
        assertThat(page.amountDue()).isEqualTo("5000.00");
        assertThat(page.testMode()).isTrue();

        assertThatThrownBy(() -> payLinks.view("NotARealTokenAtAll123")).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> payLinks.view("../../etc")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("starting asks the gateway for exactly the balance in paise; the same link while it is unchanged")
    void start() {
        String token = token(as(() -> payLinks.urlFor(invoiceEntity())));
        String first = payLinks.start(token).redirectUrl();
        assertThat(first).contains("/pay/" + token + "/simulated/plink_sim_");
        assertThat(payLinks.start(token).redirectUrl()).isEqualTo(first);
        assertThat(as(() -> attempts.findAll())).singleElement()
                .satisfies(a -> assertThat(a.getAmountPaise()).isEqualTo(500000L));

        // 1,234.56 paid at the counter: the balance changes, so a new link for the rest.
        as(() -> payments.record(new RecordPaymentRequest(asha.id(), new BigDecimal("1234.56"), PaymentMethod.CASH,
                null, null, null, List.of())));
        String second = payLinks.start(token).redirectUrl();
        assertThat(second).isNotEqualTo(first);
        assertThat(as(() -> attempts.findAll())).extracting(PaymentLinkAttempt::getAmountPaise, PaymentLinkAttempt::getStatus)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(500000L, PaymentLinkAttempt.Status.CANCELLED),
                        org.assertj.core.groups.Tuple.tuple(376544L, PaymentLinkAttempt.Status.OPEN));
    }

    // ---------------------------------------------------- paying and records

    @Test
    @DisplayName("paid: a normal receipt, method Online, received by Online; the invoice paid; the parent told")
    void paid() {
        String token = token(as(() -> payLinks.urlFor(invoiceEntity())));
        String linkId = linkId(payLinks.start(token).redirectUrl());

        assertThat(simulated.pay(token, linkId)).isEqualTo(OnlinePaymentService.Outcome.RECORDED);

        OnlinePayment recorded = as(() -> onlinePayments.findAll()).getFirst();
        assertThat(recorded.getStatus()).isEqualTo(OnlinePayment.Status.RECORDED);
        assertThat(recorded.getConfirmedBy()).isEqualTo(OnlinePayment.ConfirmedBy.WEBHOOK);
        assertThat(recorded.getAmountPaise()).isEqualTo(500000L);
        PaymentResponse receipt = as(() -> payments.forStudent(asha.id())).getFirst();
        assertThat(receipt.method()).isEqualTo(PaymentMethod.ONLINE);
        assertThat(receipt.amount()).isEqualTo("5000.00");
        assertThat(receipt.referenceNumber()).isEqualTo("UPI " + recorded.getGatewayPaymentId());
        assertThat(receipt.receivedByName()).isEqualTo("Online");
        assertThat(as(() -> invoiceEntity().getStatus())).isEqualTo(InvoiceStatus.PAID);

        assertThat(payLinks.view(token).state()).isEqualTo(PayState.PAID);
        assertThat(payLinks.view(token).receiptNumber()).isEqualTo(receipt.receiptNumber());
        assertThat(as(() -> outbox.findAll())).filteredOn(m -> m.getAlert() == ParentAlert.PAYMENT_RECEIVED)
                .singleElement().satisfies(m -> assertThat(m.getBody())
                        .contains("we received Rs 5,000.00 for Asha Rao").contains("Receipt " + receipt.receiptNumber()));
        assertThatThrownBy(() -> payLinks.start(token)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("the same webhook twice records one receipt")
    void duplicate() {
        String token = token(as(() -> payLinks.urlFor(invoiceEntity())));
        String linkId = linkId(payLinks.start(token).redirectUrl());
        byte[] body = event(linkId, "pay_dup_1", 500000L, "INR", "captured");
        String signature = WebhookSignature.sign(body, WEBHOOK_SECRET);

        assertThat(online.webhook(schoolUuid, body, signature)).isEqualTo(OnlinePaymentService.Outcome.RECORDED);
        assertThat(online.webhook(schoolUuid, body, signature)).isEqualTo(OnlinePaymentService.Outcome.DUPLICATE);
        assertThat(as(() -> payments.forStudent(asha.id()))).hasSize(1);
        assertThat(as(() -> onlinePayments.findAll())).hasSize(1);
    }

    @Test
    @DisplayName("a wrong signature, a tampered amount, or another school's secret: refused, nothing recorded")
    void refused() {
        String token = token(as(() -> payLinks.urlFor(invoiceEntity())));
        String linkId = linkId(payLinks.start(token).redirectUrl());
        byte[] body = event(linkId, "pay_x_1", 500000L, "INR", "captured");
        String signature = WebhookSignature.sign(body, WEBHOOK_SECRET);
        byte[] tampered = new String(body, StandardCharsets.UTF_8).replace("500000", "500001").getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> online.webhook(schoolUuid, body, "00" + signature.substring(2)))
                .isInstanceOf(OnlinePaymentService.Refused.class);
        assertThatThrownBy(() -> online.webhook(schoolUuid, tampered, signature))
                .isInstanceOf(OnlinePaymentService.Refused.class);
        assertThatThrownBy(() -> online.webhook(schoolUuid, body, WebhookSignature.sign(body, "someone-elses")))
                .isInstanceOf(OnlinePaymentService.Refused.class);
        assertThatThrownBy(() -> online.webhook(schoolUuid, body, null)).isInstanceOf(OnlinePaymentService.Refused.class);
        assertThat(as(() -> onlinePayments.findAll())).isEmpty();
        assertThat(as(() -> payments.forStudent(asha.id()))).isEmpty();
    }

    @Test
    @DisplayName("money taken but a check fails: kept as Refund due with the reason, admins told, no receipt")
    void refundDue() {
        String token = token(as(() -> payLinks.urlFor(invoiceEntity())));
        String linkId = linkId(payLinks.start(token).redirectUrl());

        // The gateway reports a different amount from the one the link asked.
        assertThat(signed(event(linkId, "pay_amt", 400000L, "INR", "captured")))
                .isEqualTo(OnlinePaymentService.Outcome.REFUND_DUE);
        // A link this school never made.
        assertThat(signed(event("plink_unknown", "pay_unknown", 500000L, "INR", "captured")))
                .isEqualTo(OnlinePaymentService.Outcome.REFUND_DUE);
        // Not captured: no money taken, so nothing to keep.
        assertThat(signed(event(linkId, "pay_failed", 500000L, "INR", "failed")))
                .isEqualTo(OnlinePaymentService.Outcome.IGNORED);

        assertThat(as(() -> onlinePayments.findAll())).extracting(OnlinePayment::getGatewayPaymentId, OnlinePayment::getStatus,
                        OnlinePayment::getReason)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("pay_amt", OnlinePayment.Status.REFUND_DUE,
                                "Paid Rs 4000.00, but the link asked for Rs 5000.00"),
                        org.assertj.core.groups.Tuple.tuple("pay_unknown", OnlinePayment.Status.REFUND_DUE,
                                "Paid through a link this school did not create"));
        assertThat(as(() -> payments.forStudent(asha.id()))).isEmpty();
        assertThat(as(() -> notifications.findAll())).filteredOn(n -> n.getType() == NotificationType.SYSTEM)
                .extracting(n -> n.getTitle()).containsOnly("Online payment needs a refund").hasSize(2);
        assertThat(as(() -> online.refundsDue())).isEqualTo(2);
    }

    @Test
    @DisplayName("paid at the counter while paying online: the whole online payment is Refund due")
    void paidAtTheCounterMeanwhile() {
        String token = token(as(() -> payLinks.urlFor(invoiceEntity())));
        String linkId = linkId(payLinks.start(token).redirectUrl());
        as(() -> payments.record(new RecordPaymentRequest(asha.id(), new BigDecimal("5000.00"), PaymentMethod.CASH,
                null, null, null, List.of())));

        assertThat(simulated.pay(token, linkId)).isEqualTo(OnlinePaymentService.Outcome.REFUND_DUE);
        assertThat(as(() -> onlinePayments.findAll())).singleElement().satisfies(p -> {
            assertThat(p.getStatus()).isEqualTo(OnlinePayment.Status.REFUND_DUE);
            assertThat(p.getReason()).contains("already paid");
        });
        assertThat(as(() -> payments.forStudent(asha.id()))).hasSize(1);
        assertThat(payLinks.view(token).state()).isEqualTo(PayState.REFUND_DUE);

        // Refunded in Razorpay; recorded here with how.
        UUID id = as(() -> onlinePayments.findAll()).getFirst().getUuid();
        assertThat(as(() -> online.markRefunded(id, "Refunded in Razorpay on 7 Oct")).status()).isEqualTo("REFUNDED");
        assertThatThrownBy(() -> as(() -> online.markRefunded(id, "Again"))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("no webhook: after 30 minutes the server asks the gateway, and records what it reports")
    void reconciliation() {
        String token = token(as(() -> payLinks.urlFor(invoiceEntity())));
        String linkId = linkId(payLinks.start(token).redirectUrl());
        ((SimulatedGateway) gateway).pay(linkId, 500000L); // paid, but the webhook never came

        assertThat(online.reconcile(schoolId, Instant.now())).isZero(); // too soon to ask
        assertThat(online.reconcile(schoolId, Instant.now().plus(Duration.ofMinutes(31)))).isEqualTo(1);
        assertThat(as(() -> onlinePayments.findAll())).singleElement().satisfies(p -> {
            assertThat(p.getStatus()).isEqualTo(OnlinePayment.Status.RECORDED);
            assertThat(p.getConfirmedBy()).isEqualTo(OnlinePayment.ConfirmedBy.GATEWAY_API);
        });
        assertThat(online.reconcile(schoolId, Instant.now().plus(Duration.ofMinutes(41)))).isZero();
    }

    @Test
    @DisplayName("the pay page and webhook of one school never reach another's")
    void schoolsKeptApart() {
        Long other = newSchool("Elsewhere");
        UUID otherUuid = transactionTemplate.execute(s -> schoolRepository.findById(other).orElseThrow().getUuid());
        String token = token(as(() -> payLinks.urlFor(invoiceEntity())));
        String linkId = linkId(payLinks.start(token).redirectUrl());
        byte[] body = event(linkId, "pay_cross", 500000L, "INR", "captured");

        // Sent to the other school, which has no online payments: refused.
        assertThatThrownBy(() -> online.webhook(otherUuid, body, WebhookSignature.sign(body, WEBHOOK_SECRET)))
                .isInstanceOf(OnlinePaymentService.Refused.class);
        List<OnlinePayment> theirPayments = in(other, () -> onlinePayments.findAll());
        List<PaymentLinkAttempt> theirLinks = in(other, () -> attempts.findAll());
        assertThat(theirPayments).isEmpty();
        assertThat(theirLinks).isEmpty();
    }

    @Test
    @DisplayName("fee reminders carry the pay link only while online payments are on")
    void reminderLink() {
        LocalDate due = invoice.dueDate();
        as(() -> reminders.remind(due.minusDays(3)));
        assertThat(as(() -> outbox.findAll())).singleElement()
                .satisfies(m -> assertThat(m.getBody()).contains(" Pay online: https://school.example/pay/"));

        as(() -> settingsService.update(new OnlinePaymentDtos.UpdateSettings(false, false, null, null, null)));
        as(() -> reminders.remind(due.plusDays(1)));
        assertThat(as(() -> outbox.findAll())).filteredOn(m -> m.getAlert() == ParentAlert.FEE_OVERDUE)
                .singleElement().satisfies(m -> assertThat(m.getBody()).doesNotContain("Pay online"));
    }

    // ---------------------------------------------------------------- helpers

    private void turnOn(String keyId) {
        as(() -> settingsService.update(new OnlinePaymentDtos.UpdateSettings(true, false, keyId,
                "secret-key-9999", WEBHOOK_SECRET)));
    }

    private OnlinePaymentService.Outcome signed(byte[] body) {
        return online.webhook(schoolUuid, body, WebhookSignature.sign(body, WEBHOOK_SECRET));
    }

    /** A payment_link.paid event shaped as Razorpay sends it. */
    private byte[] event(String linkId, String paymentId, long paise, String currency, String status) {
        Map<String, Object> event = Map.of("entity", "event", "event", "payment_link.paid",
                "payload", Map.of(
                        "payment_link", Map.of("entity", Map.of("id", linkId, "amount", paise, "currency", currency)),
                        "payment", Map.of("entity", Map.of("id", paymentId, "amount", paise, "currency", currency,
                                "status", status, "method", "upi", "created_at", Instant.now().getEpochSecond()))));
        return json.writeValueAsString(event).getBytes(StandardCharsets.UTF_8);
    }

    private com.schoolmanagement.finance.Invoice invoiceEntity() {
        return invoiceRepository.findByUuid(invoice.id()).orElseThrow();
    }

    private static String token(String url) {
        return url.substring(url.lastIndexOf('/') + 1);
    }

    private static String linkId(String redirect) {
        return redirect.substring(redirect.lastIndexOf('/') + 1);
    }

    private Long newSchool(String prefix) {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School(prefix + " " + u, "OP" + u, "op" + u, premium)).getId();
        });
    }

    private <T> T in(Long school, Supplier<T> action) {
        return TenantContext.runAs(school, () -> transactionTemplate.execute(s -> action.get()));
    }

    private <T> T as(Supplier<T> action) {
        return in(schoolId, action);
    }

    private void signInAs(Long school, String roleCode) {
        Long userId = in(school, () -> {
            var role = roleRepository.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(school, roleCode.toLowerCase() + "+" + UUID.randomUUID().toString().substring(0, 8)
                    + "@school.test", passwordEncoder.encode("IrrelevantPass12345"), "Online", "Office");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        UserPrincipal principal = UserPrincipal.from(
                in(school, () -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
