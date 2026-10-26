package com.schoolmanagement.security;

import com.schoolmanagement.communication.PortalFixture;
import com.schoolmanagement.communication.PortalFixture.SchoolRef;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * The before-launch list from security review pass 2 (2026-10-23):
 * item 5, forgot password answers the same way and in the same time for
 * every email; item 6, a daily cap on registering a school; item 10, a spam
 * trap and a daily cap on the book-a-demo form.
 *
 * <p>The reset worker is replaced by one held behind a gate, so the test can
 * show the answer comes back before any lookup has run, without guessing
 * at timings.
 */
@SpringBootTest(properties = {
        "app.security.rate-limits.register-school-per-day=2",
        "app.security.rate-limits.demo-requests-per-day=2"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Before launch")
class BeforeLaunchTest {

    /** Held shut until a test opens it; then every waiting reset request runs. */
    private static volatile CountDownLatch gate = new CountDownLatch(0);

    @TestBean(name = "passwordResetWorkExecutor")
    private TaskExecutor gatedWork;

    static TaskExecutor gatedWork() {
        return task -> Thread.ofVirtual().start(() -> {
            try {
                gate.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            task.run();
        });
    }

    @Autowired private MockMvc mvc;
    @Autowired private ApplicationContext context;
    @Autowired private JdbcTemplate jdbc;

    private SchoolRef school;
    private Long userId;
    private String email;
    /** A second account for the timing test: links to one account have a cooldown. */
    private String timingEmail;

    @BeforeAll
    void setUp() {
        PortalFixture fixture = new PortalFixture(context);
        school = fixture.school("Before Launch");
        userId = fixture.accountWithRoles(school);
        email = fixture.emailOf(school, userId);
        timingEmail = fixture.emailOf(school, fixture.accountWithRoles(school));
    }

    // ============================================================ item 5

    @Test
    @DisplayName("forgot password answers before any lookup has run, and only then is the link made")
    void resetAnswersBeforeTheWork() throws Exception {
        int before = linksFor(userId);
        gate = new CountDownLatch(1);
        try {
            int known = status(from("198.51.100.51", json(post("/api/v1/auth/forgot-password"), "{\"email\":\"" + email + "\"}")));
            int unknown = status(from("198.51.100.52", json(post("/api/v1/auth/forgot-password"),
                    "{\"email\":\"nobody-" + UUID.randomUUID() + "@example.com\"}")));
            assertThat(known).isEqualTo(202);
            assertThat(unknown).isEqualTo(202);
            // Answered, and no new link exists yet: the request did not wait for it.
            assertThat(linksFor(userId)).isEqualTo(before);
        } finally {
            gate.countDown();
        }
        // The work, once let through, makes the link as before.
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (linksFor(userId) == before && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }
        assertThat(linksFor(userId)).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("forgot password takes about as long for a known email as for an unknown one")
    void resetTimingDoesNotTell() throws Exception {
        gate = new CountDownLatch(0);
        List<Long> known = new ArrayList<>();
        List<Long> unknown = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            known.add(timed(from("198.51.100.53", json(post("/api/v1/auth/forgot-password"), "{\"email\":\"" + timingEmail + "\"}"))));
            unknown.add(timed(from("198.51.100.54", json(post("/api/v1/auth/forgot-password"),
                    "{\"email\":\"ghost-" + i + "-" + UUID.randomUUID() + "@example.com\"}"))));
        }
        // Before, a known email took about 100 ms longer. Medians, generously.
        assertThat(Math.abs(median(known) - median(unknown))).isLessThan(40);
    }

    // ============================================================ item 6

    @Test
    @DisplayName("registering schools: two a day from one address here, then refused until tomorrow; another address is not")
    void registrationsAreCappedPerDay() throws Exception {
        String address = "198.51.100.61";
        assertThat(status(from(address, register()))).isEqualTo(201);
        assertThat(status(from(address, register()))).isEqualTo(201);
        var refused = mvc.perform(from(address, register())).andReturn().getResponse();
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getContentAsString()).contains("try again tomorrow");
        assertThat(status(from("198.51.100.62", register()))).isEqualTo(201);
    }

    // ============================================================ item 10

    @Test
    @DisplayName("the demo form: a filled-in hidden field is thanked as usual and stored nowhere")
    void demoSpamTrap() throws Exception {
        String trapped = "bot-" + UUID.randomUUID() + "@example.com";
        var reply = mvc.perform(from("198.51.100.71", demo(trapped, "\"website\":\"http://spam.example\","))).andReturn().getResponse();
        assertThat(reply.getStatus()).isEqualTo(201);
        assertThat(reply.getContentAsString()).contains("Thank you");
        assertThat(demoRows(trapped)).isZero();

        // A person, with the field left empty, is stored.
        String person = "person-" + UUID.randomUUID() + "@example.com";
        assertThat(status(from("198.51.100.72", demo(person, "\"website\":\"\",")))).isEqualTo(201);
        assertThat(demoRows(person)).isEqualTo(1);
    }

    @Test
    @DisplayName("the demo form: two a day from one address here, then refused until tomorrow")
    void demoIsCappedPerDay() throws Exception {
        String address = "198.51.100.73";
        assertThat(status(from(address, demo("a-" + UUID.randomUUID() + "@example.com", "")))).isEqualTo(201);
        assertThat(status(from(address, demo("b-" + UUID.randomUUID() + "@example.com", "")))).isEqualTo(201);
        var refused = mvc.perform(from(address, demo("c-" + UUID.randomUUID() + "@example.com", ""))).andReturn().getResponse();
        assertThat(refused.getStatus()).isEqualTo(429);
        assertThat(refused.getContentAsString()).contains("try again tomorrow");
    }

    // ============================================================ helpers

    private int linksFor(Long user) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM password_reset_tokens WHERE user_id = ?", Integer.class, user);
        return n == null ? 0 : n;
    }

    private int demoRows(String address) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM demo_requests WHERE email = ?", Integer.class, address);
        return n == null ? 0 : n;
    }

    private static MockHttpServletRequestBuilder register() {
        String id = "bl" + UUID.randomUUID().toString().substring(0, 8);
        return json(post("/api/v1/auth/register-school"), """
                {"schoolName":"Launch %s","subdomain":"%s","adminFirstName":"A","adminLastName":"B",
                 "adminEmail":"%s@example.com","password":"Register-Pass-2026"}""".formatted(id, id, id));
    }

    private static MockHttpServletRequestBuilder demo(String email, String extra) {
        return json(post("/api/v1/public/demo-requests"), """
                {%s"fullName":"Meena Rao","schoolName":"Green Valley","city":"Bengaluru",
                 "phone":"+91 98450 12345","email":"%s","consent":true}""".formatted(extra, email));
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

    private long timed(MockHttpServletRequestBuilder request) throws Exception {
        long start = System.nanoTime();
        assertThat(status(request)).isEqualTo(202);
        return Duration.ofNanos(System.nanoTime() - start).toMillis();
    }

    private static long median(List<Long> values) {
        List<Long> sorted = values.stream().sorted().toList();
        return sorted.get(sorted.size() / 2);
    }
}
