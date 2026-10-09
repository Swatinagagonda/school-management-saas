package com.schoolmanagement.finance.online;

import com.schoolmanagement.academics.AcademicStructureService;
import com.schoolmanagement.academics.dto.ClassRequest;
import com.schoolmanagement.academics.dto.ClassResponse;
import com.schoolmanagement.academics.dto.SectionRequest;
import com.schoolmanagement.academics.dto.SectionResponse;
import com.schoolmanagement.finance.FeeFrequency;
import com.schoolmanagement.finance.FeeHeadType;
import com.schoolmanagement.finance.FeeSetupService;
import com.schoolmanagement.finance.InvoiceRepository;
import com.schoolmanagement.finance.InvoiceService;
import com.schoolmanagement.finance.InvoiceStatus;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.communication.NotificationRepository;
import com.schoolmanagement.communication.NotificationType;
import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.finance.PaymentService;
import com.schoolmanagement.finance.dto.FeeHeadRequest;
import com.schoolmanagement.finance.dto.FeeStructureItemRequest;
import com.schoolmanagement.finance.dto.FeeStructureRequest;
import com.schoolmanagement.finance.dto.GenerateInvoicesRequest;
import com.schoolmanagement.finance.dto.InvoiceSummary;
import com.schoolmanagement.finance.dto.PaymentAllocationRequest;
import com.schoolmanagement.finance.dto.PaymentResponse;
import com.schoolmanagement.finance.dto.RecordPaymentRequest;
import com.schoolmanagement.finance.online.OnlinePaymentService.Outcome;
import com.schoolmanagement.finance.online.dto.OnlinePaymentDtos;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.messaging.OutboxMessage;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Online payments arriving at the same moment (STEP 2C-b), through the
 * simulated gateway, whose webhook is signed exactly as Razorpay's.
 *
 * <p>Not inside a test transaction: every webhook commits on its own thread,
 * so the receipts really race for the school's receipt counter and the same
 * payment's two deliveries really race for one invoice. The threads wait at a
 * barrier and are released together; the test pool's 5 connections make them
 * queue, as a busy server's would.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Online fee payment, concurrently")
class OnlinePaymentConcurrencyTest {

    private static final String WEBHOOK_SECRET = "whsec-concurrency-1234";
    private static final int PARENTS = 50;
    private static final long FEE_PAISE = 123456L;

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
    @Autowired private OnlinePaymentRepository onlinePayments;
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
    @Autowired private ObjectMapper json;

    private Long schoolId;
    private UUID schoolUuid;
    /** One per student: the student, and the link opened to pay the month's invoice. */
    private final List<Payer> payers = new ArrayList<>();
    /** The school admin, at the fee counter. */
    private Authentication clerk;

    private record Payer(StudentDetail student, UUID invoiceId, String linkId) {
    }

    /** What one side of a race came to: its result, or the exception it ended with. */
    private record Result<T>(T value, Throwable error) {
    }

    @BeforeEach
    void setUp() {
        schoolId = newSchool();
        schoolUuid = transactionTemplate.execute(s -> schoolRepository.findById(schoolId).orElseThrow().getUuid());
        signInAsAdmin();
        LocalDate today = as(() -> clock.today());
        LocalDate start = today.minusMonths(6).withDayOfMonth(1);
        as(() -> sessionRepository.save(new AcademicSession("Current", start, start.plusYears(1).minusDays(1), true)));
        ClassResponse grade5 = as(() -> academics.createClass(new ClassRequest("Grade 5", 5, null)));
        SectionResponse fiveA = as(() -> academics.createSection(grade5.id(), new SectionRequest("A", 60, null)));
        List<StudentDetail> admitted = IntStream.rangeClosed(1, PARENTS + 1).mapToObj(i -> as(() ->
                students.admit(new StudentRequest("Child" + i, "Rao", LocalDate.of(2015, 1, 1), Gender.FEMALE,
                        today.minusMonths(1), null, null, null, null, null, null, null, null, null,
                        List.of(new GuardianRequest("Parent" + i, "Rao", "98450 1%04d".formatted(i), null, null, null,
                                null, Relationship.MOTHER, true, false, false, null)), fiveA.id(), null)))).toList();
        var tuition = as(() -> feeSetup.createHead(new FeeHeadRequest(
                "Tuition", "TUITION", FeeHeadType.RECURRING, new BigDecimal("1234.56"), false, 0)));
        as(() -> feeSetup.createStructure(new FeeStructureRequest("Grade 5 fees", grade5.id(), null,
                List.of(new FeeStructureItemRequest(tuition.id(), new BigDecimal("1234.56"), FeeFrequency.MONTHLY, 10)))));
        as(() -> invoices.generate(new GenerateInvoicesRequest(YearMonth.from(today).toString(), today, null, null)));
        as(() -> settingsService.update(new OnlinePaymentDtos.UpdateSettings(true, false, "rzp_test_Conc123",
                "secret-key-9999", WEBHOOK_SECRET)));

        for (StudentDetail student : admitted) {
            InvoiceSummary invoice = as(() -> invoices.forStudent(student.id())).getFirst();
            String url = as(() -> payLinks.urlFor(invoiceRepository.findByUuid(invoice.id()).orElseThrow()));
            String redirect = payLinks.start(url.substring(url.lastIndexOf('/') + 1)).redirectUrl();
            payers.add(new Payer(student, invoice.id(), redirect.substring(redirect.lastIndexOf('/') + 1)));
        }
        // The webhooks come from the gateway, with nobody signed in.
        clerk = SecurityContextHolder.getContext().getAuthentication();
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("50 invoices paid at the same moment: 50 receipts numbered 1 to 50, each invoice paid once")
    void fiftyAtOnce() throws Exception {
        List<Payer> fifty = payers.subList(0, PARENTS);
        List<Callable<Outcome>> deliveries = IntStream.range(0, PARENTS).<Callable<Outcome>>mapToObj(i -> {
            byte[] body = event(fifty.get(i).linkId(), "pay_conc_" + i);
            return () -> online.webhook(schoolUuid, body, WebhookSignature.sign(body, WEBHOOK_SECRET));
        }).toList();

        assertThat(values(together(deliveries))).hasSize(PARENTS).containsOnly(Outcome.RECORDED);

        List<PaymentResponse> receipts = new ArrayList<>();
        for (Payer payer : fifty) {
            // Each invoice paid in full, by exactly one receipt.
            InvoiceSummary invoice = as(() -> invoices.forStudent(payer.student().id())).getFirst();
            assertThat(invoice.status()).isEqualTo(InvoiceStatus.PAID);
            assertThat(new BigDecimal(invoice.balanceAmount())).isEqualByComparingTo("0");
            assertThat(new BigDecimal(invoice.paidAmount())).isEqualByComparingTo("1234.56");
            List<PaymentResponse> theirs = as(() -> payments.forStudent(payer.student().id()));
            assertThat(theirs).singleElement().satisfies(r -> assertThat(r.amount()).isEqualTo("1234.56"));
            receipts.addAll(theirs);
        }
        // Unique, no gaps, no repeats: exactly 1 to 50.
        assertThat(receipts.stream().map(r -> serial(r.receiptNumber())).sorted().toList())
                .containsExactlyElementsOf(IntStream.rangeClosed(1, PARENTS).boxed().toList());

        // Recorded once each: 50 online payments, none Refund due; one "Payment received" per parent.
        List<OnlinePayment> recorded = as(() -> onlinePayments.findAll());
        assertThat(recorded).hasSize(PARENTS).allSatisfy(p -> assertThat(p.getStatus()).isEqualTo(OnlinePayment.Status.RECORDED));
        assertThat(recorded).extracting(OnlinePayment::getGatewayPaymentId).doesNotHaveDuplicates();
        List<OutboxMessage> told = as(() -> outbox.findAll()).stream()
                .filter(m -> m.getAlert() == ParentAlert.PAYMENT_RECEIVED).toList();
        assertThat(told).hasSize(PARENTS).extracting(OutboxMessage::getStudentId).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("the same payment message delivered twice at once: one receipt, the other delivery a duplicate, not an error")
    void sameMessageTwiceAtOnce() throws Exception {
        Payer payer = payers.getLast();
        byte[] body = event(payer.linkId(), "pay_twice");
        String signature = WebhookSignature.sign(body, WEBHOOK_SECRET);
        Callable<Outcome> delivery = () -> online.webhook(schoolUuid, body, signature);

        // An error would make the gateway send it yet again; each delivery must answer cleanly.
        assertThat(values(together(List.of(delivery, delivery)))).containsExactlyInAnyOrder(Outcome.RECORDED, Outcome.DUPLICATE);

        InvoiceSummary invoice = as(() -> invoices.forStudent(payer.student().id())).getFirst();
        assertThat(invoice.status()).isEqualTo(InvoiceStatus.PAID);
        assertThat(new BigDecimal(invoice.paidAmount())).isEqualByComparingTo("1234.56");
        assertThat(as(() -> payments.forStudent(payer.student().id()))).singleElement()
                .satisfies(r -> assertThat(serial(r.receiptNumber())).isEqualTo(1));
        assertThat(as(() -> onlinePayments.findAll())).singleElement()
                .satisfies(p -> assertThat(p.getStatus()).isEqualTo(OnlinePayment.Status.RECORDED));
        assertThat(as(() -> outbox.findAll())).filteredOn(m -> m.getAlert() == ParentAlert.PAYMENT_RECEIVED).hasSize(1);
    }

    @Test
    @DisplayName("paid at the counter and online at the same moment: one applied, the online one otherwise Refund due, never overpaid")
    void counterAndOnlineAtOnce() throws Exception {
        // Ten invoices, each raced once. The webhook has more to do before it
        // reaches the invoice, so the counter starts 0 to 900 ms later across
        // the races: both orders of arrival then occur, each checked below.
        List<Payer> raced = payers.subList(0, 10);
        int onlineWon = 0;
        for (int round = 0; round < raced.size(); round++) {
            Payer payer = raced.get(round);
            long counterLater = round * 100L;
            String paymentId = "pay_race_" + payer.student().id();
            byte[] body = event(payer.linkId(), paymentId);
            Callable<Object> fromGateway = () -> online.webhook(schoolUuid, body, WebhookSignature.sign(body, WEBHOOK_SECRET));
            Callable<Object> atCounter = () -> {
                Thread.sleep(counterLater);
                SecurityContextHolder.getContext().setAuthentication(clerk);
                try {
                    return as(() -> payments.record(new RecordPaymentRequest(payer.student().id(), new BigDecimal("1234.56"),
                            PaymentMethod.CASH, null, null, null,
                            List.of(new PaymentAllocationRequest(payer.invoiceId(), new BigDecimal("1234.56"))))));
                } finally {
                    SecurityContextHolder.clearContext();
                }
            };
            List<Result<Object>> results = together(List.of(fromGateway, atCounter));
            Result<Object> gatewayResult = results.get(0);
            Result<Object> counterResult = results.get(1);

            // The gateway's delivery always answers cleanly: an error would only make it send again.
            assertThat(gatewayResult.error()).as("the webhook for %s", paymentId).isNull();
            Outcome outcome = (Outcome) gatewayResult.value();
            assertThat(outcome).isIn(Outcome.RECORDED, Outcome.REFUND_DUE);

            // Exactly one applied: the invoice paid once, never past zero, by a single receipt.
            InvoiceSummary invoice = as(() -> invoices.forStudent(payer.student().id())).getFirst();
            assertThat(invoice.status()).isEqualTo(InvoiceStatus.PAID);
            assertThat(new BigDecimal(invoice.paidAmount())).isEqualByComparingTo("1234.56");
            assertThat(new BigDecimal(invoice.balanceAmount())).isEqualByComparingTo("0");
            List<PaymentResponse> receipts = as(() -> payments.forStudent(payer.student().id()));
            assertThat(receipts).hasSize(1);

            OnlinePayment record = as(() -> onlinePayments.findAll()).stream()
                    .filter(p -> p.getGatewayPaymentId().equals(paymentId)).findFirst().orElseThrow();
            if (outcome == Outcome.RECORDED) {
                onlineWon++;
                // The counter was refused, with a reason the clerk can act on, and took nothing.
                assertThat(counterResult.error()).as("the counter, after the online payment")
                        .isInstanceOf(BusinessRuleException.class);
                assertThat(receipts.getFirst().method()).isEqualTo(PaymentMethod.ONLINE);
                assertThat(record.getStatus()).isEqualTo(OnlinePayment.Status.RECORDED);
            } else {
                // The counter's cash applied; the money taken online is kept to refund.
                assertThat(counterResult.error()).as("the counter, before the online payment").isNull();
                assertThat(receipts.getFirst().method()).isEqualTo(PaymentMethod.CASH);
                assertThat(record.getStatus()).isEqualTo(OnlinePayment.Status.REFUND_DUE);
                assertThat(record.getReason()).contains("already paid");
            }
        }
        int refunds = raced.size() - onlineWon;
        assertThat(onlineWon).as("races the online payment reached first").isPositive();
        assertThat(refunds).as("races the counter reached first").isPositive();
        // Each Refund due told the admins once.
        assertThat(as(() -> notifications.findAll())).filteredOn(n -> n.getType() == NotificationType.SYSTEM)
                .extracting(n -> n.getTitle()).hasSize(refunds).containsOnly("Online payment needs a refund");
        assertThat(as(() -> online.refundsDue())).isEqualTo(refunds);
        // One receipt per race, numbered 1 to 10: no gaps or repeats.
        List<Integer> serials = new ArrayList<>();
        for (Payer payer : raced) {
            as(() -> payments.forStudent(payer.student().id())).forEach(r -> serials.add(serial(r.receiptNumber())));
        }
        assertThat(serials.stream().sorted().toList()).containsExactlyElementsOf(IntStream.rangeClosed(1, 10).boxed().toList());
    }

    // ---------------------------------------------------------------- helpers

    /** Runs every task on its own thread, all released at once; each one's result or exception, in order. */
    private static <T> List<Result<T>> together(List<Callable<T>> tasks) throws Exception {
        CyclicBarrier gate = new CyclicBarrier(tasks.size());
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    gate.await(30, TimeUnit.SECONDS);
                    return task.call();
                }));
            }
            List<Result<T>> results = new ArrayList<>();
            for (Future<T> future : futures) {
                try {
                    results.add(new Result<>(future.get(2, TimeUnit.MINUTES), null));
                } catch (ExecutionException failed) {
                    results.add(new Result<>(null, failed.getCause()));
                }
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    /** The values, failing on the first task that ended in an exception. */
    private static <T> List<T> values(List<Result<T>> results) {
        results.forEach(r -> assertThat(r.error()).as("a task failed").isNull());
        return results.stream().map(Result::value).toList();
    }

    /** RCP-2026-000042 is 42. */
    private static int serial(String receiptNumber) {
        return Integer.parseInt(receiptNumber.substring(receiptNumber.lastIndexOf('-') + 1));
    }

    /** A captured payment_link.paid event for the full fee, shaped as Razorpay sends it. */
    private byte[] event(String linkId, String paymentId) {
        Map<String, Object> event = Map.of("entity", "event", "event", "payment_link.paid",
                "payload", Map.of(
                        "payment_link", Map.of("entity", Map.of("id", linkId, "amount", FEE_PAISE, "currency", "INR")),
                        "payment", Map.of("entity", Map.of("id", paymentId, "amount", FEE_PAISE, "currency", "INR",
                                "status", "captured", "method", "upi", "created_at", Instant.now().getEpochSecond()))));
        return json.writeValueAsString(event).getBytes(StandardCharsets.UTF_8);
    }

    private Long newSchool() {
        TenantContext.clear();
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return transactionTemplate.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Concurrent " + u, "OC" + u, "oc" + u, premium)).getId();
        });
    }

    private <T> T as(Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> transactionTemplate.execute(s -> action.get()));
    }

    private void signInAsAdmin() {
        Long userId = as(() -> {
            var role = roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow();
            User user = new User(schoolId, "admin+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Online", "Office");
            user.addRole(role);
            return userRepository.save(user).getId();
        });
        UserPrincipal principal = UserPrincipal.from(as(() -> userRepository.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
