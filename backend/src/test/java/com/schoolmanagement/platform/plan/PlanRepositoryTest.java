package com.schoolmanagement.platform.plan;

import com.schoolmanagement.support.PostgresDataJpaTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PostgresDataJpaTest
@DisplayName("PlanRepository")
class PlanRepositoryTest {

    @Autowired
    private PlanRepository planRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("seeds the four subscription plans via migration V2")
    void seedsFourPlans() {
        List<Plan> plans = planRepository.findAllByActiveTrueOrderByDisplayOrderAsc();

        // Other tests add throw-away plans coded "T" + 8 hex (PlanGuardTest);
        // they share this database, so they are left out here (2026-11-13).
        assertThat(plans)
                .extracting(Plan::getCode)
                .filteredOn(code -> !code.matches("T[0-9a-f]{8}"))
                .containsExactly("FREE", "STARTER", "STANDARD", "PREMIUM");
    }

    @Test
    @DisplayName("stores prices as integer minor units")
    void storesPricesAsMinorUnits() {
        Plan starter = planRepository.findByCode("STARTER").orElseThrow();

        // Rs. 3,000/month == 300000 paisa. An integer, so it cannot drift.
        assertThat(starter.getPriceMinor()).isEqualTo(300_000L);
        // Rupees since the plans were re-priced for India.
        assertThat(starter.getCurrency()).isEqualTo("INR");
    }

    @Test
    @DisplayName("PREMIUM has unlimited students, others are capped")
    void premiumIsUnlimited() {
        Plan premium = planRepository.findByCode("PREMIUM").orElseThrow();
        Plan free = planRepository.findByCode("FREE").orElseThrow();

        assertThat(premium.hasUnlimitedStudents()).isTrue();
        assertThat(premium.getMaxStudents()).isNull();
        assertThat(premium.allowsStudentCount(10_000_000L)).isTrue();

        assertThat(free.hasUnlimitedStudents()).isFalse();
        assertThat(free.getMaxStudents()).isEqualTo(100);
        assertThat(free.allowsStudentCount(100)).isTrue();
        assertThat(free.allowsStudentCount(101)).isFalse();
    }

    @Test
    @DisplayName("campus limits match the published plans")
    void campusLimitsMatchPublishedPlans() {
        assertThat(planRepository.findByCode("FREE").orElseThrow().getMaxCampuses()).isEqualTo(1);
        assertThat(planRepository.findByCode("STARTER").orElseThrow().getMaxCampuses()).isEqualTo(1);
        assertThat(planRepository.findByCode("STANDARD").orElseThrow().getMaxCampuses()).isEqualTo(2);
        assertThat(planRepository.findByCode("PREMIUM").orElseThrow().getMaxCampuses()).isEqualTo(5);
    }

    @Test
    @DisplayName("rejects a duplicate plan code at the database level")
    void rejectsDuplicateCode() {
        Plan duplicate = new Plan("FREE", "Another Free", 0L, "PKR", 50, 1, 9);

        assertThatThrownBy(() -> {
            planRepository.save(duplicate);
            entityManager.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("rejects a negative price via the CHECK constraint")
    void rejectsNegativePrice() {
        Plan invalid = new Plan("NEGATIVE", "Invalid", -1L, "PKR", 10, 1, 9);

        assertThatThrownBy(() -> {
            planRepository.save(invalid);
            entityManager.flush();
        }).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("populates audit fields automatically on insert")
    void populatesAuditFields() {
        Plan plan = planRepository.save(new Plan("TEST_AUDIT", "Audit", 100L, "PKR", 10, 1, 99));
        entityManager.flush();

        assertThat(plan.getId()).isNotNull();
        assertThat(plan.getCreatedAt()).isNotNull();
        assertThat(plan.getUpdatedAt()).isNotNull();
        assertThat(plan.getCreatedBy()).isEqualTo("system");
        assertThat(plan.getVersion()).isNotNull();
    }

    @Test
    @DisplayName("returns empty rather than null for an unknown code")
    void returnsEmptyForUnknownCode() {
        Optional<Plan> result = planRepository.findByCode("DOES_NOT_EXIST");

        assertThat(result).isEmpty();
    }
}
