package com.schoolmanagement.iam.auth;

import com.schoolmanagement.iam.auth.dto.ChangePasswordRequest;
import com.schoolmanagement.iam.auth.dto.LoginRequest;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.iam.role.Role;
import com.schoolmanagement.iam.role.RoleRepository;
import com.schoolmanagement.iam.token.RefreshTokenRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.iam.user.UserStatus;
import com.schoolmanagement.platform.plan.PlanRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.platform.school.SchoolStatus;
import com.schoolmanagement.security.jwt.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Security behaviour of the authentication flow, against real PostgreSQL.
 *
 * <p>These are the tests that matter most in the whole project so far: each one
 * corresponds to a way the system could leak accounts or sessions.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("Authentication")
class AuthServiceIntegrationTest {

    private static final String PASSWORD = "CorrectHorseBattery9";

    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private SchoolRepository schoolRepository;
    @Autowired private PlanRepository planRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private User user;
    private School school;

    @BeforeEach
    void setUp() {
        var plan = planRepository.findByCode("FREE").orElseThrow();
        String unique = UUID.randomUUID().toString().substring(0, 8);

        school = schoolRepository.saveAndFlush(
                new School("Test School " + unique, "T" + unique, "t" + unique, plan));

        Role adminRole = roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow();

        user = new User(school.getId(), "user-" + unique + "@example.com",
                passwordEncoder.encode(PASSWORD), "Test", "User");
        user.addRole(adminRole);
        user = userRepository.saveAndFlush(user);
    }

    private LoginRequest login(String password) {
        return new LoginRequest(user.getEmail(), password);
    }

    // =====================================================================

    @Test
    @DisplayName("the signed-in user carries the school's logo address for the menu, versioned; none without a logo")
    void carriesTheSchoolLogo() {
        assertThat(authService.login(login(PASSWORD), "127.0.0.1", "test").user().schoolLogoUrl()).isNull();

        school.setLogoUrl("schools/" + school.getId() + "/logo/7f3a9c.png");
        schoolRepository.saveAndFlush(school);

        // A new upload changes the version, so a cached old logo is never shown.
        assertThat(authService.login(login(PASSWORD), "127.0.0.1", "test").user().schoolLogoUrl())
                .isEqualTo("/settings/school/logo?v=7f3a9c");
    }

    @Test
    @DisplayName("valid credentials return an access and refresh token pair")
    void validLoginReturnsTokens() {
        LoginResponse response = authService.login(login(PASSWORD), "127.0.0.1", "test");

        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(900);
        assertThat(response.user().email()).isEqualTo(user.getEmail());
        assertThat(response.user().roles()).contains("SCHOOL_ADMIN");
    }

    @Test
    @DisplayName("the same email at two schools does not break login")
    void sharedEmailAcrossSchoolsStillLogsIn() {
        // Email is unique PER SCHOOL, not globally, so this is a legitimate
        // situation: one person teaching at two schools. Looking the address
        // up as a single result throws NonUniqueResultException and turns a
        // valid login into a 500 for BOTH people.
        var plan = planRepository.findByCode("FREE").orElseThrow();
        String unique = UUID.randomUUID().toString().substring(0, 8);
        String sharedEmail = "shared-" + unique + "@example.com";
        String otherPassword = "DifferentPass99";

        School otherSchool = schoolRepository.saveAndFlush(
                new School("Other " + unique, "O" + unique, "o" + unique, plan));
        Role adminRole = roleRepository.findSystemRoleByCode("SCHOOL_ADMIN").orElseThrow();

        User atThisSchool = new User(school.getId(), sharedEmail,
                passwordEncoder.encode(PASSWORD), "Here", "Person");
        atThisSchool.addRole(adminRole);
        userRepository.saveAndFlush(atThisSchool);

        User atOtherSchool = new User(otherSchool.getId(), sharedEmail,
                passwordEncoder.encode(otherPassword), "There", "Person");
        atOtherSchool.addRole(adminRole);
        userRepository.saveAndFlush(atOtherSchool);

        // Each person signs in with their own password and reaches their own
        // school, rather than either of them getting a 500.
        LoginResponse first = authService.login(
                new LoginRequest(sharedEmail, PASSWORD), "127.0.0.1", "test");
        assertThat(first.user().schoolName()).isEqualTo(school.getName());

        LoginResponse second = authService.login(
                new LoginRequest(sharedEmail, otherPassword), "127.0.0.1", "test");
        assertThat(second.user().schoolName()).isEqualTo(otherSchool.getName());
    }

    @Test
    @DisplayName("the issued access token verifies and carries the tenant claim")
    void accessTokenCarriesTenantClaim() {
        LoginResponse response = authService.login(login(PASSWORD), "127.0.0.1", "test");

        var claims = jwtService.parseAndVerify(response.accessToken());

        assertThat(claims.getSubject()).isEqualTo(user.getUuid().toString());
        assertThat(claims.get("uid", Long.class)).isEqualTo(user.getId());
        assertThat(claims.get("sid", Long.class)).isEqualTo(school.getId());
        assertThat(claims.getIssuer()).isEqualTo("school-management");
    }

    @Test
    @DisplayName("a wrong password and an unknown email give the SAME message")
    void failuresAreIndistinguishable() {
        Throwable wrongPassword = org.assertj.core.api.Assertions.catchThrowable(
                () -> authService.login(login("WrongPassword123"), "127.0.0.1", "test"));

        Throwable unknownEmail = org.assertj.core.api.Assertions.catchThrowable(
                () -> authService.login(
                        new LoginRequest("nobody@example.com", "WrongPassword123"), "127.0.0.1", "test"));

        // Identical message and type: the endpoint cannot be used to discover
        // which email addresses are registered.
        assertThat(wrongPassword).isInstanceOf(AuthService.AuthenticationFailedException.class);
        assertThat(unknownEmail).isInstanceOf(AuthService.AuthenticationFailedException.class);
        assertThat(wrongPassword.getMessage()).isEqualTo(unknownEmail.getMessage());
    }

    @Test
    @DisplayName("the password hash is never exposed in the response")
    void hashIsNeverExposed() {
        LoginResponse response = authService.login(login(PASSWORD), "127.0.0.1", "test");

        assertThat(response.toString()).doesNotContain(user.getPasswordHash());
        assertThat(response.user().toString()).doesNotContain(user.getPasswordHash());
        assertThat(user.toString()).doesNotContain(user.getPasswordHash());
    }

    @Test
    @DisplayName("passwords are stored as BCrypt, never in plain text")
    void passwordsAreBcryptHashed() {
        User stored = userRepository.findById(user.getId()).orElseThrow();

        assertThat(stored.getPasswordHash()).startsWith("$2a$12$");
        assertThat(stored.getPasswordHash()).isNotEqualTo(PASSWORD);
        assertThat(passwordEncoder.matches(PASSWORD, stored.getPasswordHash())).isTrue();
    }

    @Test
    @DisplayName("repeated failures lock the account, and the lock is enforced")
    void repeatedFailuresLockTheAccount() {
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThatThrownBy(() -> authService.login(login("WrongPassword123"), "127.0.0.1", "test"))
                    .isInstanceOf(AuthService.AuthenticationFailedException.class);
        }

        // Even the CORRECT password is now refused -- with the same answer as a
        // wrong password, so the lock does not reveal that the email is real
        // (security review pass 2, finding 4). It was a distinct 423 with the
        // unlock time.
        String wrongPassword = messageOf(() -> authService.login(
                new LoginRequest("nobody-" + UUID.randomUUID() + "@example.com", PASSWORD), "127.0.0.1", "test"));
        assertThatThrownBy(() -> authService.login(login(PASSWORD), "127.0.0.1", "test"))
                .isInstanceOf(AuthService.AuthenticationFailedException.class)
                .hasMessage(wrongPassword)
                .hasMessageContaining("paused for 15 minutes");

        assertThat(userRepository.findById(user.getId()).orElseThrow().isLockedOut()).isTrue();
    }

    @Test
    @DisplayName("a locked account takes as long to refuse as an unknown one")
    void lockedAccountIsNotFasterToRefuse() {
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThatThrownBy(() -> authService.login(login("WrongPassword123"), "127.0.0.1", "test"));
        }
        // A BCrypt check at strength 12 takes well over 50 ms; the old locked
        // path hashed nothing and answered in a few milliseconds.
        long started = System.nanoTime();
        assertThatThrownBy(() -> authService.login(login(PASSWORD), "127.0.0.1", "test"));
        assertThat(java.time.Duration.ofNanos(System.nanoTime() - started)).isGreaterThan(java.time.Duration.ofMillis(50));
    }

    @Test
    @DisplayName("once a lock runs out, the count starts again: one wrong attempt does not lock again")
    void anExpiredLockStartsTheCountAgain() {
        // Five failures with a lock that has already run out.
        for (int attempt = 0; attempt < 5; attempt++) {
            user.recordFailedLogin(5, java.time.Duration.ofSeconds(-1));
        }
        user = userRepository.saveAndFlush(user);
        assertThat(user.isLockedOut()).isFalse();

        assertThatThrownBy(() -> authService.login(login("WrongPassword123"), "127.0.0.1", "test"))
                .isInstanceOf(AuthService.AuthenticationFailedException.class);

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(reloaded.isLockedOut()).isFalse();
        // And the right password works.
        assertThat(authService.login(login(PASSWORD), "127.0.0.1", "test").accessToken()).isNotBlank();
    }

    private static String messageOf(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException refused) {
            return refused.getMessage();
        }
        throw new AssertionError("expected a refusal");
    }

    @Test
    @DisplayName("a successful login clears the failure counter")
    void successfulLoginClearsFailureCounter() {
        assertThatThrownBy(() -> authService.login(login("WrongPassword123"), "127.0.0.1", "test"));
        assertThat(userRepository.findById(user.getId()).orElseThrow().getFailedLoginAttempts()).isEqualTo(1);

        authService.login(login(PASSWORD), "127.0.0.1", "test");

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getFailedLoginAttempts()).isZero();
        assertThat(reloaded.getLastLoginAt()).isNotNull();
    }

    @Test
    @DisplayName("a suspended user cannot sign in even with the right password")
    void suspendedUserCannotLogIn() {
        user.setStatus(UserStatus.SUSPENDED);
        userRepository.saveAndFlush(user);

        assertThatThrownBy(() -> authService.login(login(PASSWORD), "127.0.0.1", "test"))
                .isInstanceOf(AuthService.AccountSuspendedException.class);
    }

    @Test
    @DisplayName("a user of a suspended school cannot sign in")
    void suspendedSchoolBlocksLogin() {
        school.setStatus(SchoolStatus.SUSPENDED);
        schoolRepository.saveAndFlush(school);

        assertThatThrownBy(() -> authService.login(login(PASSWORD), "127.0.0.1", "test"))
                .isInstanceOf(AuthService.SchoolSuspendedException.class);
    }

    @Test
    @DisplayName("refresh rotates the token and revokes the old one")
    void refreshRotatesTheToken() {
        LoginResponse first = authService.login(login(PASSWORD), "127.0.0.1", "test");

        LoginResponse second = authService.refresh(first.refreshToken(), "127.0.0.1", "test");

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());

        var oldToken = refreshTokenRepository
                .findByTokenHash(jwtService.hashRefreshToken(first.refreshToken()))
                .orElseThrow();
        assertThat(oldToken.isRevoked()).isTrue();
        assertThat(oldToken.getReplacedById()).isNotNull();
    }

    @Test
    @DisplayName("an unknown refresh token is rejected")
    void unknownRefreshTokenRejected() {
        assertThatThrownBy(() -> authService.refresh("not-a-real-token", "127.0.0.1", "test"))
                .isInstanceOf(AuthService.AuthenticationFailedException.class);
    }

    @Test
    @DisplayName("refresh tokens are stored hashed, never in plain text")
    void refreshTokensAreStoredHashed() {
        LoginResponse response = authService.login(login(PASSWORD), "127.0.0.1", "test");

        // The raw value must not be findable; only its hash is stored.
        assertThat(refreshTokenRepository.findByTokenHash(response.refreshToken())).isEmpty();
        assertThat(refreshTokenRepository
                .findByTokenHash(jwtService.hashRefreshToken(response.refreshToken()))).isPresent();
    }

    @Test
    @DisplayName("logout revokes the session")
    void logoutRevokesSession() {
        LoginResponse response = authService.login(login(PASSWORD), "127.0.0.1", "test");

        authService.logout(response.refreshToken());

        assertThatThrownBy(() -> authService.refresh(response.refreshToken(), "127.0.0.1", "test"))
                .isInstanceOf(AuthService.AuthenticationFailedException.class);
    }

    @Test
    @DisplayName("changing the password requires the current one")
    void changePasswordRequiresCurrentPassword() {
        assertThatThrownBy(() -> authService.changePassword(
                user.getId(), new ChangePasswordRequest("WrongCurrent1", "BrandNewPassword9")))
                .isInstanceOf(AuthService.AuthenticationFailedException.class);
    }

    @Test
    @DisplayName("the new password must differ from the current one")
    void newPasswordMustDiffer() {
        assertThatThrownBy(() -> authService.changePassword(
                user.getId(), new ChangePasswordRequest(PASSWORD, PASSWORD)))
                .isInstanceOf(com.schoolmanagement.common.error.BusinessRuleException.class);
    }

    @Test
    @DisplayName("changing the password works and the old one stops working")
    void changePasswordWorks() {
        String newPassword = "AnotherStrongPass7";

        authService.changePassword(user.getId(), new ChangePasswordRequest(PASSWORD, newPassword));

        assertThatThrownBy(() -> authService.login(login(PASSWORD), "127.0.0.1", "test"))
                .isInstanceOf(AuthService.AuthenticationFailedException.class);

        assertThat(authService.login(login(newPassword), "127.0.0.1", "test").accessToken()).isNotBlank();
    }

    @Test
    @DisplayName("a SCHOOL_ADMIN has school permissions but never platform:manage")
    void schoolAdminCannotManageThePlatform() {
        LoginResponse response = authService.login(login(PASSWORD), "127.0.0.1", "test");

        assertThat(response.user().permissions())
                .contains("student:create", "fee:collect")
                .doesNotContain("platform:manage");
    }
}
