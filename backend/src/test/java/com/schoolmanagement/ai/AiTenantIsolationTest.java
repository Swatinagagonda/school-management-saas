package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiSettingsRequest;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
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
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The AI tables (V61) are kept per school by the database itself (owner, 2026-11-28): a second school reads none
 * of the first school's settings or usage rows, even with raw SQL, and cannot add a row for the first school.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("AI tables, per school")
class AiTenantIsolationTest {

    @Autowired private AiService ai;
    @Autowired private AiSettingsRepository settings;
    @Autowired private AiUsageRepository usage;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private TransactionTemplate tx;

    private Long schoolA;
    private Long schoolB;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        schoolA = school();
        schoolB = school();
        as(schoolA, () -> ai.change(new AiSettingsRequest(true, AiSettings.Mode.SIMULATED, true, 300, null, null)));
        as(schoolA, () -> usage.save(new AiUsage(AiFeature.EXPLAIN, AiUsage.Outcome.OK, true, LocalDate.now())));
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("the second school reads nothing from ai_settings or ai_usage, through the app or raw SQL")
    void readsNothing() {
        assertThat(as(schoolA, () -> settings.findAll())).hasSize(1);
        assertThat(as(schoolA, () -> usage.findAll())).hasSize(1);

        assertThat(as(schoolB, () -> settings.findAll())).isEmpty();
        assertThat(as(schoolB, () -> usage.findAll())).isEmpty();
        assertThat(as(schoolB, () -> count("SELECT count(*) FROM ai_settings"))).isZero();
        assertThat(as(schoolB, () -> count("SELECT count(*) FROM ai_usage"))).isZero();
        assertThat(as(schoolB, () -> ai.settings().enabled())).isFalse();
    }

    @Test
    @DisplayName("the second school cannot insert a row for the first school into ai_settings")
    void cannotInsertSettings() {
        Long first = schoolA;
        assertThatThrownBy(() -> as(schoolB, () -> entityManager.createNativeQuery("""
                        INSERT INTO ai_settings (school_id, enabled, mode, student_helper_on, monthly_limit,
                                                 created_at, updated_at, version)
                        VALUES (:other, true, 'SIMULATED', true, 5, NOW(), NOW(), 0)
                        """).setParameter("other", first).executeUpdate()))
                .isInstanceOf(Exception.class);
    }

    @Test
    @DisplayName("the second school cannot insert a row for the first school into ai_usage")
    void cannotInsertUsage() {
        Long first = schoolA;
        assertThatThrownBy(() -> as(schoolB, () -> entityManager.createNativeQuery("""
                        INSERT INTO ai_usage (school_id, portal, feature, outcome, simulated, used_on,
                                              created_at, updated_at, version)
                        VALUES (:other, 'STUDENT', 'EXPLAIN', 'OK', true, CURRENT_DATE, NOW(), NOW(), 0)
                        """).setParameter("other", first).executeUpdate()))
                .isInstanceOf(Exception.class);
        assertThat(as(schoolA, () -> usage.findAll())).hasSize(1);
    }

    private long count(String sql) {
        return ((Number) entityManager.createNativeQuery(sql).getSingleResult()).longValue();
    }

    private Long school() {
        var premium = planRepository.findByCode("PREMIUM").orElseThrow();
        return tx.execute(status -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schoolRepository.save(new School("Iso " + u, "IS" + u, "is" + u, premium)).getId();
        });
    }

    private <T> T as(Long schoolId, Supplier<T> action) {
        return TenantContext.runAs(schoolId, () -> tx.execute(status -> action.get()));
    }
}
