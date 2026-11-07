package com.schoolmanagement.iam.auth;

import com.schoolmanagement.iam.auth.dto.LoginRequest;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Two doors (owner, 2026-11-07): the Super Admin signs in only at the platform
 * page, school accounts only at the school pages. The wrong kind of account
 * gets the same answer as a wrong password; the wrong-password pause stays.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Platform sign-in door")
class PlatformDoorTest {

    private static final String PASSWORD = "Correct-Horse-2026";

    @Autowired private AuthService auth;
    @Autowired private UserRepository users;
    @Autowired private RoleRepository roles;
    @Autowired private SchoolRepository schools;
    @Autowired private PlanRepository plans;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate tx;

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    @DisplayName("the Super Admin signs in at the platform door, and is refused at the staff door like a wrong password")
    void superAdmin() {
        String email = "owner+" + tag() + "@platform.test";
        account(null, email, "SUPER_ADMIN");

        assertThat(auth.login(new LoginRequest(email, PASSWORD), "127.0.0.1", "test", true).user().platformUser()).isTrue();
        assertThatThrownBy(() -> auth.login(new LoginRequest(email, PASSWORD), "127.0.0.1", "test"))
                .isInstanceOf(AuthService.AuthenticationFailedException.class);
    }

    @Test
    @DisplayName("a school account is refused at the platform door, and still signs in at the staff door")
    void schoolAccount() {
        String u = tag();
        Long schoolId = tx.execute(s -> schools.save(new School("Door " + u, "DR" + u, "dr" + u,
                plans.findByCode("FREE").orElseThrow())).getId());
        String email = "head+" + u + "@school.test";
        account(schoolId, email, "SCHOOL_ADMIN");

        assertThatThrownBy(() -> auth.login(new LoginRequest(email, PASSWORD), "127.0.0.1", "test", true))
                .isInstanceOf(AuthService.AuthenticationFailedException.class);
        assertThat(auth.login(new LoginRequest(email, PASSWORD), "127.0.0.1", "test").user().platformUser()).isFalse();
    }

    @Test
    @DisplayName("wrong passwords at the platform door count towards the pause as before")
    void pause() {
        String email = "owner+" + tag() + "@platform.test";
        Long id = account(null, email, "SUPER_ADMIN");
        assertThatThrownBy(() -> auth.login(new LoginRequest(email, "wrong-password"), "127.0.0.1", "test", true))
                .isInstanceOf(AuthService.AuthenticationFailedException.class);
        Integer attempts = tx.execute(s -> users.findById(id).orElseThrow().getFailedLoginAttempts());
        assertThat(attempts).isEqualTo(1);
    }

    private static String tag() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private Long account(Long schoolId, String email, String roleCode) {
        return TenantContext.runAs(schoolId == null ? TenantContext.NO_TENANT : schoolId, () -> tx.execute(s -> {
            var role = roles.findSystemRoleByCode(roleCode).orElseThrow();
            User user = new User(schoolId, email, passwordEncoder.encode(PASSWORD), "Test", "User");
            user.addRole(role);
            return users.save(user).getId();
        }));
    }
}
