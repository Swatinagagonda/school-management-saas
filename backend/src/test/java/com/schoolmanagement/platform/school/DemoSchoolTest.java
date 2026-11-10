package com.schoolmanagement.platform.school;

import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.error.TooManyRequestsException;
import com.schoolmanagement.iam.auth.AuthService;
import com.schoolmanagement.iam.auth.DemoSignInService;
import com.schoolmanagement.iam.auth.DemoSignInService.DemoRole;
import com.schoolmanagement.iam.auth.SignInLimits;
import com.schoolmanagement.iam.auth.dto.LoginRequest;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.admin.PlatformPaymentService;
import com.schoolmanagement.platform.admin.PlatformSchoolService;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.subscription.ReadOnlyInterceptor;
import com.schoolmanagement.platform.subscription.SubscriptionGate;
import com.schoolmanagement.platform.subscription.SubscriptionState;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The public demo school (owner, 2026-11-09): its own DEMO-001 IDs, a mark
 * that never changes, left out of the Super Admin's lists and payments, no
 * plan dates, read-only for visitors, and a passwordless door that opens
 * demo accounts only.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Demo school")
class DemoSchoolTest {

    private static final String PASSWORD = "Correct-Horse-2026";

    @Autowired private SchoolRepository schools;
    @Autowired private PlanRepository plans;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate tx;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private DemoSignInService demoSignIn;
    @Autowired private AuthService auth;
    @Autowired private SignInLimits limits;
    @Autowired private PlatformSchoolService platformSchools;
    @Autowired private PlatformPaymentService platformPayments;
    @Autowired private SubscriptionGate gate;
    @Autowired private ReadOnlyInterceptor interceptor;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    @Test
    @DisplayName("a demo school gets DEMO-nnn and takes no SCH number; a real school's ID is unchanged")
    void ids() {
        School real1 = realSchool();
        School demo = demoSchool();
        School real2 = realSchool();

        assertThat(demo.getSchoolId()).matches("DEMO-\\d{3,}");
        assertThat(demo.getSchoolNumber()).isNull();
        assertThat(real1.getSchoolId()).startsWith("SCH");
        assertThat(real1.getDemoNumber()).isNull();
        assertThat(real2.getSchoolNumber()).isEqualTo(real1.getSchoolNumber() + 1);
    }

    @Test
    @DisplayName("the demo mark never changes: a real school cannot become demo, nor a demo school real")
    void markFixed() {
        School real = realSchool();
        School demo = demoSchool();
        assertThatThrownBy(() -> jdbc.update("UPDATE schools SET is_demo = true WHERE id = ?", real.getId()))
                .hasMessageContaining("demo");
        assertThatThrownBy(() -> jdbc.update("UPDATE schools SET is_demo = false WHERE id = ?", demo.getId()))
                .hasMessageContaining("demo");
    }

    @Test
    @DisplayName("the Super Admin never sees the demo school: not listed, not found, no payments")
    void superAdmin() {
        School demo = demoSchool();
        assertThat(platformSchools.list(demo.getName(), null, false, 0, 20).content()).isEmpty();
        assertThat(platformSchools.list(demo.getSchoolId(), null, false, 0, 20).content()).isEmpty();
        assertThat(platformSchools.endingSoon()).noneMatch(e -> e.toString().contains(demo.getName()));
        assertThatThrownBy(() -> platformSchools.detail(demo.getUuid())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> platformPayments.preview(demo.getUuid(), null, 12))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("no plan dates, no banners, and the nightly jobs leave it alone")
    void noExpiry() {
        School demo = demoSchool();
        SubscriptionState state = gate.stateOf(demo);
        assertThat(state.phase()).isEqualTo(SubscriptionState.Phase.ACTIVE);
        assertThat(state.endsOn()).isNull();
        assertThat(state.daysLeft()).isNull();
        assertThat(state.readOnlyFrom()).isNull();
        assertThat(gate.permitsWrites(demo)).isFalse();
    }

    @Test
    @DisplayName("signed in to the demo school: every save, a password change and payment keys are refused; reading and signing out are not")
    void readOnly() {
        School demo = demoSchool();
        signInAs(account(demo.getId(), "PRINCIPAL"));

        for (String uri : new String[] {"/api/v1/students", "/api/v1/auth/change-password",
                "/api/v1/finance/online/settings", "/api/v1/staff-cards/check"}) {
            assertThatThrownBy(() -> interceptor.preHandle(request("POST", uri), new MockHttpServletResponse(), null))
                    .as(uri)
                    .isInstanceOf(ReadOnlyInterceptor.ReadOnlyException.class)
                    .hasMessage("This is the demo school: you can look around, but not save.");
        }
        assertThat(interceptor.preHandle(request("GET", "/api/v1/students"), new MockHttpServletResponse(), null)).isTrue();
        assertThat(interceptor.preHandle(request("POST", "/api/v1/auth/logout"), new MockHttpServletResponse(), null)).isTrue();
    }

    @Test
    @DisplayName("the demo door opens the newest demo school's account for the chosen role")
    void demoDoor() {
        School demo = demoSchool();
        Long teacher = account(demo.getId(), "TEACHER");
        account(demo.getId(), "PRINCIPAL");

        LoginResponse response = demoSignIn.signIn(DemoRole.TEACHER, "127.0.0.1", "test");
        assertThat(response.user().schoolId()).isEqualTo(demo.getUuid());
        assertThat(response.user().roles()).contains("TEACHER").doesNotContain("SCHOOL_ADMIN");
        assertThat(response.user().demoSchool()).isTrue();
        assertThat(response.user().id()).isEqualTo(tx.execute(s -> users.findById(teacher).orElseThrow().getUuid()));
    }

    @Test
    @DisplayName("the demo door never reaches a real school, even one with the same role, and says so when the demo lacks it")
    void neverReal() {
        School real = realSchool();
        account(real.getId(), "PARENT");
        School demo = demoSchool();
        account(demo.getId(), "TEACHER");

        assertThatThrownBy(() -> demoSignIn.signIn(DemoRole.PARENT, "127.0.0.1", "test"))
                .isInstanceOf(DemoSignInService.DemoNotReadyException.class);
    }

    @Test
    @DisplayName("a copy still being built is never opened by the demo door; the ready copy stays live")
    void notReadyNotOpened() {
        School ready = demoSchool();
        account(ready.getId(), "TEACHER");
        School building = demoBeingBuilt();
        account(building.getId(), "TEACHER");

        LoginResponse response = demoSignIn.signIn(DemoRole.TEACHER, "127.0.0.1", "test");
        assertThat(response.user().schoolId()).isEqualTo(ready.getUuid());
    }

    @Test
    @DisplayName("while a copy is being built its saves go through (only the builder holds a sign-in); once ready they are refused")
    void builderSaves() {
        School building = demoBeingBuilt();
        signInAs(account(building.getId(), "SCHOOL_ADMIN"));
        assertThat(interceptor.preHandle(request("POST", "/api/v1/students"), new MockHttpServletResponse(), null)).isTrue();

        tx.executeWithoutResult(s -> {
            School school = schools.findById(building.getId()).orElseThrow();
            school.markDemoReady(java.time.Instant.now());
            schools.save(school);
        });
        assertThatThrownBy(() -> interceptor.preHandle(request("POST", "/api/v1/students"), new MockHttpServletResponse(), null))
                .isInstanceOf(ReadOnlyInterceptor.ReadOnlyException.class);
    }

    @Test
    @DisplayName("a real school can never be marked ready as a demo copy")
    void readyOnlyDemo() {
        School real = realSchool();
        assertThatThrownBy(() -> real.markDemoReady(java.time.Instant.now())).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE schools SET demo_ready_at = now() WHERE id = ?", real.getId()))
                .hasMessageContaining("ck_schools_ready_only_demo");
    }

    @Test
    @DisplayName("a demo account cannot sign in with a password: only through the demo door")
    void noPassword() {
        School demo = demoSchool();
        String email = "teacher+" + tag() + "@demo.invalid";
        account(demo.getId(), "TEACHER", email);
        assertThatThrownBy(() -> auth.login(new LoginRequest(email, PASSWORD), "127.0.0.1", "test"))
                .isInstanceOf(AuthService.AuthenticationFailedException.class);
    }

    @Test
    @DisplayName("a real school's account is never told it is in the demo school")
    void realNotDemo() {
        School real = realSchool();
        String email = "head+" + tag() + "@school.test";
        account(real.getId(), "SCHOOL_ADMIN", email);
        assertThat(auth.login(new LoginRequest(email, PASSWORD), "127.0.0.1", "test").user().demoSchool()).isFalse();
    }

    @Test
    @DisplayName("the demo door is rate-limited per connection")
    void rateLimited() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/demo");
        request.setRemoteAddr("10.9." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250));
        for (int i = 0; i < 10; i++) {
            limits.demoSignIn(request);
        }
        assertThatThrownBy(() -> limits.demoSignIn(request)).isInstanceOf(TooManyRequestsException.class);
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

    /** A finished (ready) demo copy: the one the demo door opens, read-only. */
    private School demoSchool() {
        School built = demoBeingBuilt();
        tx.executeWithoutResult(s -> {
            School school = schools.findById(built.getId()).orElseThrow();
            school.markDemoReady(java.time.Instant.now());
            schools.save(school);
        });
        return tx.execute(s -> schools.findById(built.getId()).orElseThrow());
    }

    /** A demo copy still being built (not ready). */
    private School demoBeingBuilt() {
        String u = tag();
        Long id = tx.execute(s -> schools.saveAndFlush(School.demo("Sunrise Demo " + u, "DM" + u, "dm" + u,
                plans.findByCode("FREE").orElseThrow())).getId());
        return tx.execute(s -> schools.findById(id).orElseThrow());
    }

    private Long account(Long schoolId, String roleCode) {
        return account(schoolId, roleCode, roleCode.toLowerCase() + "+" + tag() + "@school.test");
    }

    private Long account(Long schoolId, String roleCode, String email) {
        return TenantContext.runAs(schoolId, () -> tx.execute(s -> {
            var role = roles.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId, email, passwordEncoder.encode(PASSWORD), "Test", "User");
            user.addRole(role);
            return users.save(user).getId();
        }));
    }

    private void signInAs(Long userId) {
        UserPrincipal principal = UserPrincipal.from(tx.execute(s -> users.findByIdWithRolesAndPermissions(userId).orElseThrow()));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private static MockHttpServletRequest request(String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRequestURI(uri);
        return request;
    }
}
