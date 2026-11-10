package com.schoolmanagement.platform.demo;

import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * A rebuild that fails (owner, 2026-11-09): the previous copy stays live,
 * the failure is in the history, and the lock is released.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Demo rebuild that fails")
class DemoRebuildFailureTest {

    @MockitoBean private DemoSchoolBuilder builder;
    @Autowired private DemoRebuildService rebuilds;
    @Autowired private DemoCleanup cleanup;
    @Autowired private DemoHistory history;
    @Autowired private SchoolRepository schools;
    @Autowired private PlanRepository plans;
    @Autowired private TransactionTemplate tx;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("the previous copy stays live, the failure is written down, and a new rebuild can start")
    void previousStays() {
        Long live = readyCopy();
        when(builder.build(any(), any())).thenThrow(new IllegalStateException("POST /students -> 500 test"));

        DemoRebuildService.Outcome outcome = rebuilds.rebuildNow(DemoHistory.StartedBy.TEST, "test");

        assertThat(outcome.built()).isFalse();
        assertThat(outcome.detail()).contains("previous copy stays live");
        assertThat(cleanup.liveCopyId()).isEqualTo(live);
        DemoHistory.Entry rebuild = history.latest(5).stream().filter(e -> e.kind().equals("REBUILD")).findFirst().orElseThrow();
        assertThat(rebuild.status()).isEqualTo("FAILED");
        assertThat(history.running()).isFalse();
    }

    @Test
    @DisplayName("a failed build deletes its own half-built copy right away")
    void ownCopyRemoved() {
        Long live = readyCopy();
        Long[] made = new Long[1];
        when(builder.build(any(), any())).thenAnswer(call -> {
            made[0] = halfBuiltCopy();
            // A build that got as far as making accounts, as a real one does.
            accountIn(made[0]);
            DemoSchoolBuilder.Progress progress = call.getArgument(0);
            progress.started(made[0]);
            throw new IllegalStateException("POST /exams -> 500 test");
        });

        DemoRebuildService.Outcome outcome = rebuilds.rebuildNow(DemoHistory.StartedBy.TEST, "test");

        assertThat(outcome.built()).isFalse();
        assertThat(outcome.detail()).contains("half-built copy was removed");
        assertThat(schools.findById(made[0])).isEmpty();
        assertThat(cleanup.liveCopyId()).isEqualTo(live);
        assertThat(schools.findById(live)).isPresent();
    }

    @Test
    @DisplayName("a half-built copy left by an earlier build is removed when the next rebuild starts; the live copy stays")
    void leftoverRemoved() {
        Long live = readyCopy();
        Long leftover = halfBuiltCopy();
        when(builder.build(any(), any())).thenThrow(new IllegalStateException("POST /staff -> 400 test"));

        rebuilds.rebuildNow(DemoHistory.StartedBy.TEST, "test");

        assertThat(schools.findById(leftover)).isEmpty();
        assertThat(schools.findById(live)).isPresent();
        assertThat(cleanup.liveCopyId()).isEqualTo(live);
    }

    @Test
    @DisplayName("removing half-built copies never touches a ready copy or a real school")
    void halfBuiltOnly() {
        Long live = readyCopy();
        String u = UUID.randomUUID().toString().substring(0, 8);
        Long real = tx.execute(s -> schools.saveAndFlush(new School("Real " + u, "RL" + u, "rl" + u,
                plans.findByCode("FREE").orElseThrow())).getId());

        cleanup.removeHalfBuilt();

        assertThat(schools.findById(live)).isPresent();
        assertThat(schools.findById(real)).isPresent();
    }

    private void accountIn(Long schoolId) {
        TenantContext.runAs(schoolId, () -> tx.executeWithoutResult(s -> {
            User user = new User(schoolId, "office+" + UUID.randomUUID().toString().substring(0, 8) + "@demo.invalid",
                    passwordEncoder.encode("Irrelevant-2026"), "Office", "Admin");
            user.addRole(roles.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow());
            users.save(user);
        }));
    }

    private Long halfBuiltCopy() {
        String u = UUID.randomUUID().toString().substring(0, 8);
        return tx.execute(s -> schools.saveAndFlush(School.demo("Sunrise Demo " + u, "DM" + u, "dm" + u,
                plans.findByCode("FREE").orElseThrow())).getId());
    }

    private Long readyCopy() {
        String u = UUID.randomUUID().toString().substring(0, 8);
        Long id = tx.execute(s -> schools.saveAndFlush(School.demo("Sunrise Demo " + u, "DM" + u, "dm" + u,
                plans.findByCode("FREE").orElseThrow())).getId());
        tx.executeWithoutResult(s -> {
            School school = schools.findById(id).orElseThrow();
            school.markDemoReady(Instant.now());
            schools.save(school);
        });
        return id;
    }
}
