package com.schoolmanagement.platform.subscription;

import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.SchoolStatus;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Read-only mode (owner, 2026-11-07): past the plan's end and the grace days a
 * school reads and downloads but changes nothing; signing in and out stays
 * open; within the grace days nothing is blocked.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Read-only mode")
class ReadOnlyModeTest {

    @Autowired private ReadOnlyInterceptor interceptor;
    @Autowired private SubscriptionGate gate;
    @Autowired private SchoolRepository schools;
    @Autowired private PlanRepository plans;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate tx;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("a trial that ended long ago: saves are refused with the reason, reading and signing out are not")
    void readOnly() {
        Long school = school(SchoolStatus.TRIAL, Instant.now().minus(40, ChronoUnit.DAYS), null);
        signInTo(school);

        assertThatThrownBy(() -> interceptor.preHandle(request("POST", "/api/v1/students"), new MockHttpServletResponse(), null))
                .isInstanceOf(ReadOnlyInterceptor.ReadOnlyException.class)
                .hasMessageContaining("read-only");
        assertThat(interceptor.preHandle(request("GET", "/api/v1/students"), new MockHttpServletResponse(), null)).isTrue();
        assertThat(interceptor.preHandle(request("POST", "/api/v1/auth/logout"), new MockHttpServletResponse(), null)).isTrue();
        Boolean writes = tx.execute(s -> gate.permitsWrites(schools.findById(school).orElseThrow()));
        assertThat(writes).isFalse();
    }

    @Test
    @DisplayName("within the grace days, and on an active plan with no end date, saves go through")
    void notReadOnly() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        Long grace = school(SchoolStatus.ACTIVE, null, today.minusDays(2));
        signInTo(grace);
        assertThat(interceptor.preHandle(request("POST", "/api/v1/students"), new MockHttpServletResponse(), null)).isTrue();

        Long open = school(SchoolStatus.ACTIVE, null, null);
        signInTo(open);
        assertThat(interceptor.preHandle(request("PUT", "/api/v1/settings/school"), new MockHttpServletResponse(), null)).isTrue();
    }

    @Test
    @DisplayName("a parent is told to contact the school, never to renew")
    void parentMessage() {
        Long school = school(SchoolStatus.TRIAL, Instant.now().minus(40, ChronoUnit.DAYS), null);
        signInTo(school, "PARENT");
        assertThatThrownBy(() -> interceptor.preHandle(request("POST", "/api/v1/portal/leave"), new MockHttpServletResponse(), null))
                .isInstanceOf(ReadOnlyInterceptor.ReadOnlyException.class)
                .hasMessage("The school's account is temporarily read-only. Please contact the school.");
    }

    private static MockHttpServletRequest request(String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRequestURI(uri);
        return request;
    }

    private Long school(SchoolStatus status, Instant trialEnd, LocalDate paidUntil) {
        var free = plans.findByCode("FREE").orElseThrow();
        return tx.execute(s -> {
            String u = UUID.randomUUID().toString().substring(0, 8);
            School school = new School("Read-only " + u, "RO" + u, "ro" + u, free);
            school.setStatus(status);
            school.setTrialEndsAt(trialEnd);
            school.setPaidUntil(paidUntil);
            return schools.save(school).getId();
        });
    }

    private void signInTo(Long schoolId) {
        signInTo(schoolId, "SCHOOL_ADMIN");
    }

    private void signInTo(Long schoolId, String roleCode) {
        Long userId = TenantContext.runAs(schoolId, () -> tx.execute(s -> {
            var role = roles.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId, "admin+" + UUID.randomUUID().toString().substring(0, 8) + "@school.test",
                    passwordEncoder.encode("IrrelevantPass12345"), "Meena", "Rao");
            user.addRole(role);
            return users.save(user).getId();
        }));
        UserPrincipal principal = UserPrincipal.from(tx.execute(s -> users.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
