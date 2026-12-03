package com.schoolmanagement.platform.plan;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.EnumSet;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What a school's plan allows, as the Super Admin set it (owner, 2026-11-07). */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Plan limits and features")
class PlanGuardTest {

    @Autowired private PlanGuard guard;
    @Autowired private PlanRepository plans;
    @Autowired private SchoolRepository schools;
    @Autowired private TransactionTemplate tx;

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("every seeded plan has online payments and the portal; AI only on Standard and Premium (V61); INR")
    void seeded() {
        for (String code : new String[] {"FREE", "STARTER", "STANDARD", "PREMIUM"}) {
            Plan plan = plans.findByCode(code).orElseThrow();
            assertThat(plan.getFeatures()).contains(PlanFeature.ONLINE_PAYMENTS, PlanFeature.PARENT_PORTAL);
            assertThat(plan.getFeatures().contains(PlanFeature.AI)).isEqualTo(code.equals("STANDARD") || code.equals("PREMIUM"));
            assertThat(plan.getCurrency()).isEqualTo("INR");
        }
        assertThat(plans.findByCode("PREMIUM").orElseThrow().getMaxStaff()).isNull();
        assertThat(plans.findByCode("FREE").orElseThrow().getMaxStaff()).isEqualTo(25);
    }

    @Test
    @DisplayName("a plan without a feature refuses it, with the plan's name; one with it allows it")
    void features() {
        Long schoolId = schoolOn(plan(EnumSet.of(PlanFeature.ONLINE_PAYMENTS), 5));
        TenantContext.runAs(schoolId, () -> {
            assertThat(guard.has(PlanFeature.ONLINE_PAYMENTS)).isTrue();
            assertThat(guard.has(PlanFeature.PARENT_PORTAL)).isFalse();
            assertThatThrownBy(() -> guard.requireFeature(PlanFeature.PARENT_PORTAL))
                    .isInstanceOf(PlanGuard.PlanLimitException.class)
                    .hasMessageContaining("does not include Parent and student portal");
        });
    }

    @Test
    @DisplayName("the staff limit allows up to the number and refuses one more; no limit allows any")
    void staff() {
        Long limited = schoolOn(plan(EnumSet.noneOf(PlanFeature.class), 2));
        TenantContext.runAs(limited, () -> {
            guard.requireStaffRoom(2);
            assertThatThrownBy(() -> guard.requireStaffRoom(3)).hasMessageContaining("allows 2 staff");
        });
        Long open = schoolOn(plan(EnumSet.noneOf(PlanFeature.class), null));
        TenantContext.runAs(open, () -> guard.requireStaffRoom(10_000));
    }

    private Plan plan(EnumSet<PlanFeature> features, Integer maxStaff) {
        return tx.execute(s -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            Plan plan = new Plan("T" + u, "Test " + u, 0, "INR", null, 1, 99);
            plan.setFeatures(features);
            plan.setMaxStaff(maxStaff);
            return plans.save(plan);
        });
    }

    private Long schoolOn(Plan plan) {
        return tx.execute(s -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            return schools.save(new School("Plan " + u, "PL" + u, "pl" + u, plan)).getId();
        });
    }
}
