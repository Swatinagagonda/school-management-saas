package com.schoolmanagement.platform.demo;

import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The demo cleanup, held to the strictest rules (owner, 2026-11-09): only
 * schools marked demo, only after 7 days, never the live copy, never a real
 * school -- in code and in the database -- counted first, refused when the
 * count is unusual, and every cleanup written to the history.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Demo cleanup")
class DemoCleanupTest {

    @Autowired private DemoCleanup cleanup;
    @Autowired private DemoHistory history;
    @Autowired private SchoolRepository schools;
    @Autowired private PlanRepository plans;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate tx;
    @Autowired private JdbcTemplate jdbc;

    /** Copies this test made old, put back to "new" so they never become another test's targets. */
    private final List<Long> aged = new ArrayList<>();

    @AfterEach
    void tidy() {
        for (Long id : aged) {
            jdbc.update("UPDATE schools SET created_at = now() WHERE id = ?", id);
        }
        TenantContext.clear();
    }

    // ------------------------------------------------------------ never a real school

    @Test
    @DisplayName("deleteCopy refuses a real school, however old, and leaves it whole")
    void neverReal() {
        School real = realSchool();
        Long user = account(real.getId());
        age(real.getId(), 400);

        assertThatThrownBy(() -> cleanup.deleteCopy(real.getId())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not a demo copy");
        assertThat(schools.findById(real.getId())).isPresent();
        assertThat(users.findById(user)).isPresent();
    }

    @Test
    @DisplayName("the database itself refuses deleting a real school older than an hour")
    void databaseGuard() {
        School real = realSchool();
        age(real.getId(), 2);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM schools WHERE id = ?", real.getId()))
                .hasMessageContaining("never deleted");
        assertThat(schools.findById(real.getId())).isPresent();
    }

    @Test
    @DisplayName("the cleanup never touches real schools, even old ones with no SCH-less look")
    void cleanupSkipsReal() {
        School real = realSchool();
        age(real.getId(), 30);
        cleanup.cleanup(DemoHistory.StartedBy.TEST, "test", Instant.now());
        assertThat(schools.findById(real.getId())).isPresent();
    }

    // --------------------------------------------------------- never the live copy

    @Test
    @DisplayName("deleteCopy refuses the live copy (the newest ready one)")
    void neverLive() {
        School live = demo(true);
        assertThatThrownBy(() -> cleanup.deleteCopy(live.getId())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("live");
        assertThat(schools.findById(live.getId())).isPresent();
    }

    @Test
    @DisplayName("the live copy is kept even when it is older than 7 days")
    void oldLiveKept() {
        School live = demo(true);
        age(live.getId(), 20);
        cleanup.cleanup(DemoHistory.StartedBy.TEST, "test", Instant.now());
        assertThat(schools.findById(live.getId())).isPresent();
    }

    // ------------------------------------------------------------- only after 7 days

    @Test
    @DisplayName("a demo copy newer than 7 days is kept; one older is deleted, with its accounts")
    void sevenDays() {
        // Start clean: earlier test runs leave demo copies behind, which pass 7 days old and, once there are more
        // than the guard allows, make it (rightly) refuse. The guard is the app's and stays as it is.
        removeOldLeftovers();
        School older = demo(true);
        Long olderUser = account(older.getId());
        age(older.getId(), 8);
        School recent = demo(true);
        age(recent.getId(), 6);
        School live = demo(true); // the live copy, newest

        DemoCleanup.Result result = cleanup.cleanup(DemoHistory.StartedBy.TEST, "test", Instant.now());

        assertThat(result.status()).isEqualTo("DONE");
        assertThat(result.deleted()).isGreaterThanOrEqualTo(1);
        assertThat(schools.findById(older.getId())).isEmpty();
        assertThat(users.findById(olderUser)).isEmpty();
        assertThat(schools.findById(recent.getId())).isPresent();
        aged.remove(older.getId());

        // Its own leftovers: the copy it made that the cleanup rightly kept. Its live copy stays, as the app's
        // guard requires (the live copy is never deleted); the next run's newer one replaces it as live.
        aged.remove(recent.getId());
        cleanup.deleteCopy(recent.getId());
        assertThat(cleanup.liveCopyId()).isEqualTo(live.getId());
    }

    /** Demo copies older than the cleanup keeps, left by earlier test runs (never the live one): removed one by one, as the app does. */
    private void removeOldLeftovers() {
        Long live = cleanup.liveCopyId();
        jdbc.queryForList("SELECT id FROM schools WHERE is_demo AND created_at < now() - interval '7 days'", Long.class)
                .stream().filter(id -> !id.equals(live)).forEach(cleanup::deleteCopy);
    }

    @Test
    @DisplayName("deleteCopy removes a half-built copy completely: the school, its accounts and their roles (2026-11-10 fix)")
    void halfBuiltDeletedCompletely() {
        // Regression: the list of tables to empty once failed ("relation schemata does not exist"),
        // so no copy could be deleted at all. A copy with accounts must now go, all of it.
        School copy = demo(false);
        Long user = account(copy.getId());
        Long otherUser = account(copy.getId());

        cleanup.deleteCopy(copy.getId());

        assertThat(schools.findById(copy.getId())).isEmpty();
        assertThat(users.findById(user)).isEmpty();
        assertThat(users.findById(otherUser)).isEmpty();
        Integer roles = jdbc.queryForObject("SELECT count(*) FROM user_roles WHERE user_id IN (?, ?)", Integer.class, user, otherUser);
        assertThat(roles).isZero();
    }

    @Test
    @DisplayName("the safety checks stand: deleteCopy still refuses a real school and the live copy after the fix")
    void safetyUnchanged() {
        School real = realSchool();
        School live = demo(true);
        assertThatThrownBy(() -> cleanup.deleteCopy(real.getId())).hasMessageContaining("not a demo copy");
        assertThatThrownBy(() -> cleanup.deleteCopy(live.getId())).hasMessageContaining("live");
        assertThat(schools.findById(real.getId())).isPresent();
        assertThat(schools.findById(live.getId())).isPresent();
    }

    // ------------------------------------------------ counted first, refused when unusual

    @Test
    @DisplayName("more old copies than expected: nothing at all is deleted, and the refusal is in the history")
    void unusualCount() {
        demo(true);
        List<Long> many = new ArrayList<>();
        for (int i = 0; i <= DemoCleanup.MAX_PER_CLEANUP; i++) {
            School s = demo(false);
            age(s.getId(), 9);
            many.add(s.getId());
        }

        DemoCleanup.Result result = cleanup.cleanup(DemoHistory.StartedBy.TEST, "test", Instant.now());

        assertThat(result.status()).isEqualTo("REFUSED");
        assertThat(result.deleted()).isZero();
        for (Long id : many) {
            assertThat(schools.findById(id)).as("copy %d", id).isPresent();
        }
        DemoHistory.Entry last = history.latest(1).getFirst();
        assertThat(last.kind()).isEqualTo("CLEANUP");
        assertThat(last.status()).isEqualTo("REFUSED");
        assertThat(last.deletedCount()).isZero();
    }

    @Test
    @DisplayName("a target that is not a demo copy is never a target: isDemoCopy needs the mark, no SCH number, a DEMO number")
    void targetCheck() {
        assertThat(DemoCleanup.isDemoCopy(java.util.Map.of("is_demo", true, "demo_number", 3L))).isTrue();
        java.util.Map<String, Object> real = new java.util.HashMap<>();
        real.put("is_demo", false);
        real.put("school_number", 7L);
        assertThat(DemoCleanup.isDemoCopy(real)).isFalse();
        java.util.Map<String, Object> odd = new java.util.HashMap<>();
        odd.put("is_demo", true);
        odd.put("school_number", 7L);
        odd.put("demo_number", 3L);
        assertThat(DemoCleanup.isDemoCopy(odd)).isFalse();
    }

    // ------------------------------------------------------------------ history

    @Test
    @DisplayName("every cleanup is written to the history with its count")
    void historyWritten() {
        demo(true);
        DemoCleanup.Result result = cleanup.cleanup(DemoHistory.StartedBy.TEST, "test", Instant.now());
        DemoHistory.Entry last = history.latest(1).getFirst();
        assertThat(last.kind()).isEqualTo("CLEANUP");
        assertThat(last.status()).isEqualTo(result.status());
        assertThat(last.deletedCount()).isEqualTo(result.deleted());
        assertThat(last.detail()).isNotBlank();
    }

    // ------------------------------------------------------------------- the lock

    @Test
    @DisplayName("only one rebuild at a time: a second start is refused until the first finishes")
    void oneAtATime() {
        long first = history.startRebuild(DemoHistory.StartedBy.TEST, "test");
        try {
            assertThatThrownBy(() -> history.startRebuild(DemoHistory.StartedBy.TEST, "test"))
                    .isInstanceOf(DemoHistory.AlreadyRunningException.class)
                    .hasMessageContaining("already running");
        } finally {
            history.finishRebuild(first, false, null, null, "test");
        }
        long second = history.startRebuild(DemoHistory.StartedBy.TEST, "test");
        history.finishRebuild(second, false, null, null, "test");
    }

    // ------------------------------------------------------------------ helpers

    private static String tag() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private School realSchool() {
        String u = tag();
        return tx.execute(s -> schools.saveAndFlush(new School("Real " + u, "RL" + u, "rl" + u,
                plans.findByCode("FREE").orElseThrow())));
    }

    private School demo(boolean ready) {
        String u = tag();
        Long id = tx.execute(s -> schools.saveAndFlush(School.demo("Sunrise Demo " + u, "DM" + u, "dm" + u,
                plans.findByCode("FREE").orElseThrow())).getId());
        if (ready) {
            tx.executeWithoutResult(s -> {
                School school = schools.findById(id).orElseThrow();
                school.markDemoReady(Instant.now());
                schools.save(school);
            });
        }
        return tx.execute(s -> schools.findById(id).orElseThrow());
    }

    private void age(Long schoolId, int days) {
        jdbc.update("UPDATE schools SET created_at = now() - make_interval(days => ?) WHERE id = ?", days, schoolId);
        aged.add(schoolId);
    }

    private Long account(Long schoolId) {
        return TenantContext.runAs(schoolId, () -> tx.execute(s -> {
            User user = new User(schoolId, "t+" + tag() + "@demo.invalid", passwordEncoder.encode("Irrelevant-2026"), "T", "U");
            user.addRole(roles.findSystemRoleByCode("TEACHER").orElseThrow());
            return users.save(user).getId();
        }));
    }
}
