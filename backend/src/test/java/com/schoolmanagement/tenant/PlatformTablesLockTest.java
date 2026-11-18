package com.schoolmanagement.tenant;

import com.schoolmanagement.platform.plan.Plan;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.subscription.SubscriptionEvent;
import com.schoolmanagement.platform.subscription.SubscriptionEventRepository;
import com.schoolmanagement.platform.subscription.SubscriptionPayment;
import com.schoolmanagement.platform.subscription.SubscriptionPaymentRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The platform's own tables (owner, 2026-11-13, V60): demo_builds,
 * subscription_events and subscription_payments are the Super Admin's
 * records. Platform work (no school in context) reads and writes them; a
 * school account (its school in context) never sees a row, not even its own
 * school's, and cannot add one.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Platform tables are locked away from every school")
class PlatformTablesLockTest {

    private static final List<String> TABLES = List.of("demo_builds", "subscription_events", "subscription_payments");

    @Autowired private SchoolRepository schools;
    @Autowired private PlanRepository plans;
    @Autowired private SubscriptionEventRepository events;
    @Autowired private SubscriptionPaymentRepository payments;
    @Autowired private TransactionTemplate tx;
    @Autowired private EntityManager entityManager;

    private Long schoolId;

    @BeforeEach
    void oneSchoolWithPlatformRecords() {
        TenantContext.clear();
        Plan plan = plans.findByCode("STARTER").orElseThrow();
        String u = UUID.randomUUID().toString().substring(0, 8);
        schoolId = tx.execute(s -> schools.save(new School("Lock " + u, "L" + u, "l" + u, plan)).getId());
        // Written as the platform: no school in context.
        tx.executeWithoutResult(s -> {
            events.save(new SubscriptionEvent(schoolId, "PAYMENT", "Lock test", "Super Admin"));
            payments.save(new SubscriptionPayment(schoolId, plan.getId(), 12, 120_000L, SubscriptionPayment.Method.UPI,
                    "LOCK-" + u, LocalDate.now(), LocalDate.now().plusYears(1), "Super Admin"));
            entityManager.createNativeQuery("INSERT INTO demo_builds (kind, status, started_by, done_by, finished_at, school_id, detail)"
                    + " VALUES ('REBUILD', 'DONE', 'TEST', 'lock test', now(), :id, 'lock test')")
                    .setParameter("id", schoolId).executeUpdate();
        });
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("the platform sees the rows it wrote")
    void platformReads() {
        for (String table : TABLES) {
            assertThat(countAsPlatform(table)).as(table).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("signed in as the school itself, every platform table reads as empty")
    void schoolCannotRead() {
        for (String table : TABLES) {
            assertThat(countAsSchool(table)).as(table).isZero();
        }
        // And not by asking for everything either.
        Long all = TenantContext.runAs(schoolId, () -> tx.execute(s -> ((Number) entityManager
                .createNativeQuery("SELECT (SELECT count(*) FROM demo_builds) + (SELECT count(*) FROM subscription_events)"
                        + " + (SELECT count(*) FROM subscription_payments)").getSingleResult()).longValue()));
        assertThat(all).isZero();
    }

    @Test
    @DisplayName("signed in as a school, adding a row to a platform table is refused")
    void schoolCannotWrite() {
        assertThatThrownBy(() -> TenantContext.runAs(schoolId, () -> tx.execute(s -> entityManager.createNativeQuery(
                "INSERT INTO subscription_events (school_id, action, detail, done_by, done_at)"
                        + " VALUES (:id, 'PAYMENT', 'forged', 'school', now())")
                .setParameter("id", schoolId).executeUpdate())))
                .hasStackTraceContaining("row-level security");
        assertThatThrownBy(() -> TenantContext.runAs(schoolId, () -> tx.execute(s -> entityManager.createNativeQuery(
                "INSERT INTO demo_builds (kind, status, started_by, school_id) VALUES ('REBUILD', 'DONE', 'TEST', :id)")
                .setParameter("id", schoolId).executeUpdate())))
                .hasStackTraceContaining("row-level security");
        assertThat(countAsPlatform("subscription_events")).isEqualTo(1);
    }

    @Test
    @DisplayName("each platform table has row-level security switched on and forced")
    void forced() {
        for (String table : TABLES) {
            Object[] flags = (Object[]) tx.execute(s -> entityManager.createNativeQuery(
                    "SELECT relrowsecurity, relforcerowsecurity FROM pg_class WHERE relname = :t AND relkind = 'r'")
                    .setParameter("t", table).getSingleResult());
            assertThat(flags).as(table).containsExactly(true, true);
        }
    }

    private long countAsPlatform(String table) {
        return tx.execute(s -> ((Number) entityManager
                .createNativeQuery("SELECT count(*) FROM " + table + " WHERE school_id = :id")
                .setParameter("id", schoolId).getSingleResult()).longValue());
    }

    private long countAsSchool(String table) {
        return TenantContext.runAs(schoolId, () -> countAsPlatform(table));
    }
}
