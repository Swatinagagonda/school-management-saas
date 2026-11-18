package com.schoolmanagement.platform.admin;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.admin.PlatformDtos.RecordPayment;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.SchoolStatus;
import com.schoolmanagement.platform.subscription.SubscriptionPayment;
import com.schoolmanagement.platform.subscription.SubscriptionState;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Super Admin (owner, 2026-11-07): recording a payment activates the school in
 * the same step, a reference is never recorded twice, trials, suspension, the
 * list's filters, and the history of every change.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Super Admin")
class PlatformAdminTest {

    @Autowired private PlatformSchoolService schools;
    @Autowired private PlatformPaymentService payments;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository plans;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate tx;

    private UUID school;
    private String tag;

    @BeforeEach
    void setUp() {
        TenantContext.clear();
        tag = UUID.randomUUID().toString().substring(0, 8);
        var free = plans.findByCode("FREE").orElseThrow();
        school = tx.execute(s -> schoolRepository.save(new School("Sunrise " + tag, "SR" + tag, "sr" + tag, free)).getUuid());
        signInAsSuperAdmin();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("one step saves the payment and activates the school on the plan paid for, until the right day")
    void recordAndActivate() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        var preview = payments.preview(school, "STARTER", 12);
        assertThat(preview.newPaidUntil()).isEqualTo(today.plusMonths(12).minusDays(1));

        var row = payments.record(new RecordPayment(school, "STARTER", 12, new BigDecimal("36000"),
                SubscriptionPayment.Method.UPI, "UPI-" + tag, today));
        assertThat(row.amount()).isEqualTo("36000.00");
        assertThat(row.paidUntil()).isEqualTo(preview.newPaidUntil());

        var detail = schools.detail(school);
        assertThat(detail.school().phase()).isEqualTo(SubscriptionState.Phase.ACTIVE);
        assertThat(detail.school().planCode()).isEqualTo("STARTER");
        assertThat(detail.school().paidUntil()).isEqualTo(preview.newPaidUntil());
        assertThat(detail.payments()).hasSize(1);
        assertThat(detail.history()).first().satisfies(h -> {
            assertThat(h.action()).isEqualTo("PAYMENT");
            assertThat(h.detail()).contains("36000.00", "UPI-" + tag, "Starter");
            assertThat(h.doneBy()).isEqualTo("Super Admin");
        });

        // A second period starts the day after the first ends.
        var next = payments.preview(school, "STARTER", 1);
        assertThat(next.newPaidUntil()).isEqualTo(preview.newPaidUntil().plusMonths(1));
    }

    @Test
    @DisplayName("the same reference is never recorded twice; a future date is refused")
    void noDoubleEntry() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        payments.record(new RecordPayment(school, "FREE", 1, new BigDecimal("0"), SubscriptionPayment.Method.BANK, "BANK-" + tag, today));
        assertThatThrownBy(() -> payments.record(new RecordPayment(school, "FREE", 1, new BigDecimal("0"),
                SubscriptionPayment.Method.BANK, "bank-" + tag, today)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("already recorded");
        assertThatThrownBy(() -> payments.record(new RecordPayment(school, "FREE", 1, new BigDecimal("0"),
                SubscriptionPayment.Method.BANK, "X-" + tag, today.plusDays(1))))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("future");
    }

    @Test
    @DisplayName("a trial of N days shows its new end first; suspend and reactivate are written to the history")
    void trialAndSuspend() {
        var preview = schools.trialPreview(school, 10);
        var detail = schools.extendTrial(school, 10);
        assertThat(detail.school().trialEndsOn()).isEqualTo(preview.newEnd());
        assertThat(detail.school().phase()).isEqualTo(SubscriptionState.Phase.TRIAL);

        assertThat(schools.suspend(school, "Asked to pause").school().phase()).isEqualTo(SubscriptionState.Phase.SUSPENDED);
        var back = schools.reactivate(school);
        assertThat(back.school().phase()).isEqualTo(SubscriptionState.Phase.TRIAL);
        assertThat(back.history()).extracting(PlatformDtos.HistoryEntry::action)
                .containsSubsequence("REACTIVATED", "SUSPENDED", "TRIAL");
        SchoolStatus stored = tx.execute(s -> schoolRepository.findByUuid(school).orElseThrow().getStatus());
        assertThat(stored).isEqualTo(SchoolStatus.TRIAL);
    }

    @Test
    @DisplayName("search finds the school by its ID or name; a test school is hidden unless asked for")
    void list() {
        String schoolId = tx.execute(s -> schoolRepository.findByUuid(school).orElseThrow().getSchoolId());
        assertThat(schools.list(schoolId, null, true, 0, 20).content()).singleElement()
                .satisfies(r -> assertThat(r.id()).isEqualTo(school));
        assertThat(schools.list("Sunrise " + tag, null, true, 0, 20).content()).hasSize(1);

        schools.markTest(school, true);
        assertThat(schools.list("Sunrise " + tag, null, true, 0, 20).content()).isEmpty();
        assertThat(schools.list("Sunrise " + tag, null, false, 0, 20).content()).hasSize(1);
    }

    private void signInAsSuperAdmin() {
        Long id = tx.execute(s -> {
            var role = roles.findSystemRoleByCode("SUPER_ADMIN").orElseThrow();
            User admin = new User(null, "owner+" + tag + "@platform.test", passwordEncoder.encode("IrrelevantPass12345"), "Super", "Admin");
            admin.addRole(role);
            return users.save(admin).getId();
        });
        UserPrincipal principal = UserPrincipal.from(tx.execute(s -> users.findByIdWithRolesAndPermissions(id).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
