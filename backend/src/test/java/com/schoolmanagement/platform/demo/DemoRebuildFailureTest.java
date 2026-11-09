package com.schoolmanagement.platform.demo;

import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
