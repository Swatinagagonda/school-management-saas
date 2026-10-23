package com.schoolmanagement.security;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import com.schoolmanagement.finance.online.GatewaySettings;
import com.schoolmanagement.finance.online.GatewaySettingsRepository;
import com.schoolmanagement.finance.online.PublicRateLimiter;
import com.schoolmanagement.finance.online.SecretBox;
import com.schoolmanagement.finance.online.WebhookSignature;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.jwt.JwtService;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Security review pass 2 (2026-10-23), findings 2, 3, 7 and 8, over HTTP
 * against the real filter chain. Finding 4 (the lockout) is in
 * AuthServiceIntegrationTest; finding 1 (the gateway) in GatewayConfigTest.
 *
 * <p>Small limits of its own, so its own context. Each scenario uses its own
 * caller address. The limiter counts in fixed one-minute windows, so each
 * scenario first makes sure it will not straddle a minute boundary.
 */
@SpringBootTest(properties = {
        "app.security.rate-limits.sign-in-failures-per-minute=3",
        "app.security.rate-limits.password-reset-per-minute=2",
        "app.security.rate-limits.register-school-per-minute=2"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Security review pass 2")
class ReviewPass2Test {

    private static final String PASSWORD = "IrrelevantPass12345";
    private static final String WEBHOOK_SECRET = "whsec-review-pass-2";

    @Autowired private MockMvc mvc;
    @Autowired private ApplicationContext context;
    @Autowired private UserRepository users;
    @Autowired private SchoolRepository schools;
    @Autowired private GatewaySettingsRepository gatewaySettings;
    @Autowired private SecretBox secrets;
    @Autowired private JwtService jwt;

    private TransactionTemplate tx;
    private PortalFixture fixture;
    private SchoolRef school;
    private String email;
    private UUID schoolUuid;

    @BeforeAll
    void setUp() {
        tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
        fixture = new PortalFixture(context);
        school = fixture.school("Review Pass Two");
        email = fixture.emailOf(school, fixture.accountWithRoles(school));
        schoolUuid = tx.execute(s -> schools.findById(school.id()).orElseThrow().getUuid());
        TenantContext.runAs(school.id(), () -> tx.execute(s -> {
            GatewaySettings settings = new GatewaySettings();
            settings.setKeyId("rzp_test_Review2");
            settings.setKeySecretEnc(secrets.encrypt("review-key-secret"));
            settings.setWebhookSecretEnc(secrets.encrypt(WEBHOOK_SECRET));
            settings.setEnabled(true);
            return gatewaySettings.save(settings);
        }));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    // ============================================================ finding 2

    @Test
    @DisplayName("sign-in: three failures from one address, then refused there -- even the right password -- but not elsewhere")
    void signInFailuresAreLimitedPerAddress() throws Exception {
        roomInThisMinute();
        String address = "198.51.100.21";
        for (int i = 0; i < 3; i++) {
            assertThat(status(from(address, login(email, "WrongPassword" + i)))).isEqualTo(401);
        }
        // An unknown email counts the same: spraying many emails is what this stops.
        assertThat(status(from(address, login("nobody@example.com", PASSWORD)))).isEqualTo(429);
        assertThat(status(from(address, login(email, PASSWORD)))).isEqualTo(429);

        assertThat(status(from("198.51.100.22", login(email, PASSWORD)))).isEqualTo(200);
    }

    @Test
    @DisplayName("sign-in: successful sign-ins are never counted, so a school on one connection is never slowed")
    void successfulSignInsAreNotCounted() throws Exception {
        roomInThisMinute();
        for (int i = 0; i < 6; i++) {
            assertThat(status(from("198.51.100.23", login(email, PASSWORD)))).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("refresh: three unusable tokens from one address, then refused there")
    void refreshFailuresAreLimited() throws Exception {
        roomInThisMinute();
        for (int i = 0; i < 3; i++) {
            assertThat(status(from("198.51.100.24", json(post("/api/v1/auth/refresh"),
                    "{\"refreshToken\":\"made-up-" + i + "\"}")))).isEqualTo(401);
        }
        assertThat(status(from("198.51.100.24", json(post("/api/v1/auth/refresh"),
                "{\"refreshToken\":\"made-up-3\"}")))).isEqualTo(429);
    }

    @Test
    @DisplayName("forgot and reset password, and registering a school: a few a minute per address")
    void rareEndpointsAreLimited() throws Exception {
        roomInThisMinute();
        String forgot = "{\"email\":\"" + email + "\"}";
        assertThat(statuses("198.51.100.25", 3, () -> json(post("/api/v1/auth/forgot-password"), forgot)))
                .containsExactly(202, 202, 429);

        String reset = "{\"token\":\"" + "x".repeat(43) + "\",\"newPassword\":\"Brand-New-Pass-2026\"}";
        assertThat(statuses("198.51.100.26", 3, () -> json(post("/api/v1/auth/reset-password"), reset)))
                .containsExactly(400, 400, 429);

        List<Integer> registered = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            String id = "rp2" + UUID.randomUUID().toString().substring(0, 8);
            registered.add(status(from("198.51.100.27", json(post("/api/v1/auth/register-school"), """
                    {"schoolName":"Review %s","subdomain":"%s","adminFirstName":"A","adminLastName":"B",
                     "adminEmail":"%s@example.com","password":"Register-Pass-2026"}""".formatted(id, id, id)))));
        }
        assertThat(registered).containsExactly(201, 201, 429);
    }

    @Test
    @DisplayName("X-Forwarded-For does not get round the limit: the connection's own address counts")
    void forwardedForIsNotTrusted() throws Exception {
        roomInThisMinute();
        String address = "198.51.100.28";
        for (int i = 0; i < 3; i++) {
            assertThat(status(from(address, login(email, "WrongPassword" + i))
                    .header("X-Forwarded-For", "203.0.113." + i))).isEqualTo(401);
        }
        assertThat(status(from(address, login(email, PASSWORD)).header("X-Forwarded-For", "203.0.113.99")))
                .isEqualTo(429);
    }

    // ============================================================ finding 3

    @Test
    @DisplayName("webhook: junk from one address is cut off there, and never crowds out a correctly signed one")
    void webhookJunkCannotBlockRealOnes() throws Exception {
        roomInThisMinute();
        String junk = "198.51.100.31";
        for (int i = 0; i < PublicRateLimiter.WEBHOOK_REFUSED_PER_MINUTE; i++) {
            assertThat(status(from(junk, webhook("{}", null)))).isEqualTo(400);
        }
        assertThat(status(from(junk, webhook("{}", null)))).isEqualTo(429);
        // An unknown school counts as a refusal too.
        assertThat(status(from("198.51.100.32", post("/api/v1/public/payments/razorpay/webhook/" + UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{}")))).isEqualTo(404);

        // A correctly signed call is acted on even from the cut-off address:
        // behind a proxy without TRUSTED_PROXIES, Razorpay shares the junk's
        // address. And signed calls are never counted, however many.
        String event = "{\"event\":\"payment.authorized\",\"payload\":{}}";
        String signature = WebhookSignature.sign(event.getBytes(StandardCharsets.UTF_8), WEBHOOK_SECRET);
        assertThat(status(from(junk, webhook(event, signature)))).isEqualTo(200);
        for (int i = 0; i < PublicRateLimiter.WEBHOOK_REFUSED_PER_MINUTE + 5; i++) {
            assertThat(status(from("198.51.100.33", webhook(event, signature)))).isEqualTo(200);
        }
    }

    // ============================================================ finding 7

    @Test
    @DisplayName("creating a sign-in logs its id, never its email")
    void newSignInsAreLoggedByIdOnly(CapturedOutput output) {
        Long teacher = fixture.teacher(school, "Loggedteacher");
        String teacherEmail = fixture.emailOf(school, teacher);

        assertThat(output.getAll()).contains("Created login for user " + teacher + " with role TEACHER");
        assertThat(output.getAll()).doesNotContain(teacherEmail);
    }

    // ============================================================ finding 8

    @Test
    @DisplayName("a wrong method, a wrong content type and a missing file are 405, 415 and 400 -- not 500")
    void malformedRequestsAreNotServerErrors(CapturedOutput output) throws Exception {
        String admin = "Bearer " + tokenFor(fixture.adminId(school));
        UUID student = fixture.admitted(school, "Methodtest").uuid();

        var wrongMethod = mvc.perform(patch("/api/v1/students/" + student).header(HttpHeaders.AUTHORIZATION, admin))
                .andReturn().getResponse();
        assertThat(wrongMethod.getStatus()).isEqualTo(405);
        assertThat(wrongMethod.getHeader(HttpHeaders.ALLOW)).contains("PUT");

        assertThat(status(post("/api/v1/auth/login").contentType(MediaType.TEXT_PLAIN).content("hello")))
                .isEqualTo(415);

        var noFile = mvc.perform(multipart("/api/v1/students/" + student + "/photo")
                        .param("note", "no file part").header(HttpHeaders.AUTHORIZATION, admin))
                .andReturn().getResponse();
        assertThat(noFile.getStatus()).isEqualTo(400);
        assertThat(noFile.getContentAsString()).contains("Choose a file to upload");

        assertThat(output.getAll()).doesNotContain("Unhandled exception");
    }

    // ============================================================ helpers

    /** Waits, if need be, so that at least 20 seconds of this minute are left. */
    private static void roomInThisMinute() throws InterruptedException {
        long intoMinute = Instant.now().toEpochMilli() % 60_000;
        if (intoMinute > 40_000) {
            Thread.sleep(60_000 - intoMinute + 200);
        }
    }

    private String tokenFor(Long userId) {
        User user = TenantContext.runAs(school.id(), () -> tx.execute(s -> users.findById(userId).orElseThrow()));
        return jwt.issueAccessToken(user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());
    }

    private static MockHttpServletRequestBuilder login(String email, String password) {
        return json(post("/api/v1/auth/login"), "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
    }

    private MockHttpServletRequestBuilder webhook(String body, String signature) {
        MockHttpServletRequestBuilder request = post("/api/v1/public/payments/razorpay/webhook/" + schoolUuid)
                .contentType(MediaType.APPLICATION_JSON).content(body);
        return signature == null ? request : request.header("X-Razorpay-Signature", signature);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder from(String address, MockHttpServletRequestBuilder request) {
        return request.with(r -> {
            r.setRemoteAddr(address);
            return r;
        });
    }

    private int status(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    private List<Integer> statuses(String address, int times,
                                   java.util.function.Supplier<MockHttpServletRequestBuilder> request) throws Exception {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            result.add(status(from(address, request.get())));
        }
        return result;
    }
}
