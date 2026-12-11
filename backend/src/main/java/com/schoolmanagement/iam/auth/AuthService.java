package com.schoolmanagement.iam.auth;

import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.iam.auth.dto.AuthenticatedUserResponse;
import com.schoolmanagement.iam.auth.dto.ChangePasswordRequest;
import com.schoolmanagement.iam.auth.dto.LoginRequest;
import com.schoolmanagement.iam.auth.dto.LoginResponse;
import com.schoolmanagement.iam.token.RefreshToken;
import com.schoolmanagement.iam.password.PasswordResetTokenRepository;
import com.schoolmanagement.iam.token.RefreshTokenRepository;
import com.schoolmanagement.iam.token.TokenRevocationService;
import com.schoolmanagement.iam.access.AdminAccessService;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.StaffMembership;
import com.schoolmanagement.security.StudentAccountStanding;
import com.schoolmanagement.security.UserPrincipal;
import com.schoolmanagement.security.jwt.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Authentication business logic: login, refresh, logout, password change.
 *
 * <p>This is the only place that compares a password, mints a token, or
 * revokes one. Controllers translate HTTP; the rules live here.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    /**
     * The single message used for every credential failure.
     *
     * <p>Distinguishing "no such account" from "wrong password" turns the
     * login endpoint into an account-enumeration oracle: an attacker could
     * harvest which email addresses are registered without ever guessing a
     * password. One message for both closes that.
     *
     * <p>A locked account gets it too (security review pass 2, finding 4). It
     * mentions the pause because someone locked out with the right password
     * sees it, and must not conclude the password is wrong.
     */
    private String credentialFailure() {
        return "Invalid email or password. After several wrong attempts, signing in is paused for %d minutes."
                .formatted(jwtService.properties().lockoutDuration().toMinutes());
    }

    private final UserRepository userRepository;
    private final SchoolRepository schoolRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final TokenRevocationService tokenRevocationService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final StudentAccountStanding studentAccountStanding;
    private final StaffMembership staffMembership;
    private final com.schoolmanagement.leave.LeaveDecider leaveDecider;
    private final PasswordResetTokenRepository passwordResetTokenRepository;

    private final AdminAccessService adminAccess;

    public AuthService(UserRepository userRepository,
                       SchoolRepository schoolRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       TokenRevocationService tokenRevocationService,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       StudentAccountStanding studentAccountStanding,
                       StaffMembership staffMembership,
                       com.schoolmanagement.leave.LeaveDecider leaveDecider,
                       PasswordResetTokenRepository passwordResetTokenRepository,
                       AdminAccessService adminAccess) {
        this.adminAccess = adminAccess;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.userRepository = userRepository;
        this.schoolRepository = schoolRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.tokenRevocationService = tokenRevocationService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.studentAccountStanding = studentAccountStanding;
        this.staffMembership = staffMembership;
        this.leaveDecider = leaveDecider;
    }

    // =====================================================================
    // Login
    // =====================================================================

    /**
     * No rollback on a refused sign-in: the failure counter it just
     * incremented must be kept, or the lockout never engages. Rolling back
     * on these exceptions undid every recorded failure, which allowed
     * unlimited password guessing over HTTP.
     */
    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public LoginResponse login(LoginRequest request, String ipAddress, String userAgent) {
        return login(request, ipAddress, userAgent, false);
    }

    /**
     * Signs in at one of two doors (owner, 2026-11-07): the school sign-in
     * pages for school accounts, the platform page for the Super Admin. At
     * each door the other kind of account is simply not a candidate, so it
     * gets the same answer, in the same time, as an unknown email -- nothing
     * says which kind of account an address is -- and the wrong-password
     * pause works as before for the accounts that belong there.
     *
     * @param platformDoor true at the platform sign-in page
     */
    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public LoginResponse login(LoginRequest request, String ipAddress, String userAgent, boolean platformDoor) {
        // A list, not an Optional. Email is unique per school, not globally,
        // so the same address can legitimately exist at two schools. Treating
        // that as a single result throws and turns a valid login into a 500.
        List<User> candidates = userRepository.findAllByEmail(request.email()).stream()
                .filter(candidate -> candidate.isPlatformUser() == platformDoor)
                // Demo accounts open only at the demo door (owner, 2026-11-09).
                .filter(candidate -> candidate.isPlatformUser() || schoolRepository.findById(candidate.getSchoolId())
                        .map(school -> !school.isDemo()).orElse(true))
                .toList();

        if (candidates.isEmpty()) {
            // Hash anyway, so a request for an unknown account takes about as
            // long as one for a known account. Without this the response time
            // alone reveals which emails exist.
            passwordEncoder.matches(request.password(), dummyHash());
            log.debug("Login attempt for unknown email");
            throw new AuthenticationFailedException(credentialFailure());
        }

        User user = selectCandidate(candidates, request.password());

        if (user.isLockedOut()) {
            // The same answer, in the same time, as a wrong password (security
            // review pass 2, finding 4). A distinct 423 with the unlock time,
            // sent without hashing, told anyone which emails were real: an
            // unknown email never locks.
            passwordEncoder.matches(request.password(), dummyHash());
            log.warn("Login attempt on locked account {}", user.getId());
            throw new AuthenticationFailedException(credentialFailure());
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.recordFailedLogin(
                    jwtService.properties().maxFailedLoginAttempts(),
                    jwtService.properties().lockoutDuration());
            userRepository.save(user);
            log.debug("Failed login for user {} (attempt {})", user.getId(), user.getFailedLoginAttempts());
            throw new AuthenticationFailedException(credentialFailure());
        }

        // Password is correct. Account state is checked only now, so the
        // distinct messages below cannot be used to probe accounts.
        return completeSignIn(user, ipAddress, userAgent);
    }

    /**
     * After the person has proved who they are -- a password here, a code
     * sent to their phone in {@code PhoneSignInService} -- the checks every
     * sign-in shares, then the tokens.
     */
    @Transactional(noRollbackFor = AuthenticationFailedException.class)
    public LoginResponse completeSignIn(User user, String ipAddress, String userAgent) {
        if (!user.getStatus().permitsLogin()) {
            throw new AccountSuspendedException("This account is not active. Contact your administrator.");
        }

        // A student's login works only while they are at the school. Same
        // answer as a suspended account: the password was right, the access
        // is what has ended.
        if (!studentAccountStanding.permitsInOwnTransaction(user)) {
            throw new AccountSuspendedException("This account is not active. Contact your administrator.");
        }

        School school = null;
        if (!user.isPlatformUser()) {
            school = schoolRepository.findById(user.getSchoolId())
                    .orElseThrow(() -> new IllegalStateException(
                            "User " + user.getId() + " references a school that does not exist"));

            if (!school.permitsLogin()) {
                throw new SchoolSuspendedException(
                        "This school account is suspended. Please contact support.");
            }
        }

        user.recordSuccessfulLogin();
        userRepository.save(user);

        return issueTokens(user, school, ipAddress, userAgent);
    }

    /**
     * Picks which account a credential belongs to.
     *
     * <p>With one candidate this is trivial. With several -- the same email at
     * two schools -- login has nothing else to go on, so it tests the password
     * against each and takes the one that matches. That reveals nothing an
     * attacker does not already have: they supplied both values.
     *
     * <p>If none matches, the first is returned so the caller records a failed
     * attempt against a real account and the lockout counter still works.
     *
     * <p>The proper fix is to scope login by subdomain, so the tenant is known
     * before the credential is checked. That is planned for Phase 16.
     */
    private User selectCandidate(List<User> candidates, String rawPassword) {
        if (candidates.size() == 1) {
            return candidates.getFirst();
        }

        log.warn("{} accounts share this email across schools; disambiguating by credential",
                candidates.size());

        return candidates.stream()
                .filter(candidate -> passwordEncoder.matches(rawPassword, candidate.getPasswordHash()))
                .findFirst()
                .orElseGet(candidates::getFirst);
    }

    /**
     * A constant, valid BCrypt hash of a value nothing matches.
     *
     * <p>Exists purely to spend the same CPU time on an unknown account as on
     * a known one.
     */
    private String dummyHash() {
        return "$2a$12$C6UzMDM.H6dfI/f/IKcEe.7Uf6JxQEoTFsKvJmAd0WdIBaGkAZ1Hy";
    }

    // =====================================================================
    // Refresh
    // =====================================================================

    /**
     * Exchanges a refresh token for a new pair, rotating the old one.
     *
     * <p>Rotation is what makes a stolen refresh token detectable. Each token
     * is single use: presenting one that has already been used means two
     * parties hold it, so every token in the chain is revoked and both are
     * forced to log in again.
     */
    @Transactional
    public LoginResponse refresh(String rawRefreshToken, String ipAddress, String userAgent) {
        String hash = jwtService.hashRefreshToken(rawRefreshToken);

        RefreshToken stored = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new AuthenticationFailedException("Invalid refresh token"));

        if (stored.isRevoked()) {
            // Replay of a revoked token means two parties hold it, so the
            // whole chain is compromised.
            //
            // The revocation MUST commit in its own transaction. Rolling back
            // on the exception below would undo it and leave the stolen token
            // working -- see TokenRevocationService.
            tokenRevocationService.revokeAllSessionsNow(
                    stored.getUserId(), "revoked refresh token was replayed");
            throw new AuthenticationFailedException("Invalid refresh token");
        }

        if (stored.isExpired()) {
            throw new AuthenticationFailedException("Refresh token has expired. Please sign in again.");
        }

        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new AuthenticationFailedException("Invalid refresh token"));

        if (!user.canAuthenticate() || !studentAccountStanding.permitsInOwnTransaction(user)) {
            throw new AccountSuspendedException("This account is not active.");
        }

        School school = null;
        if (!user.isPlatformUser()) {
            school = schoolRepository.findById(user.getSchoolId()).orElse(null);
            if (school == null || !school.permitsLogin()) {
                throw new SchoolSuspendedException("This school account is suspended.");
            }
        }

        LoginResponse response = issueTokens(user, school, ipAddress, userAgent);

        // Link old to new so the rotation chain is auditable.
        String newHash = jwtService.hashRefreshToken(response.refreshToken());
        refreshTokenRepository.findByTokenHash(newHash)
                .ifPresent(newToken -> stored.replaceWith(newToken.getId()));
        refreshTokenRepository.save(stored);

        return response;
    }

    // =====================================================================
    // Logout
    // =====================================================================

    /** Revokes one session. */
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByTokenHash(jwtService.hashRefreshToken(rawRefreshToken))
                .ifPresent(token -> {
                    token.revoke();
                    refreshTokenRepository.save(token);
                });
        // Always succeeds. Logging out is not an operation that should be
        // able to fail from the caller's point of view.
    }

    // =====================================================================
    // Password change
    // =====================================================================

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthenticationFailedException("Account not found"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new AuthenticationFailedException("Current password is incorrect");
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("The new password must be different from the current one");
        }

        user.changePassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        // Every other session is invalidated. If the password was changed
        // because it was compromised, leaving other sessions alive would
        // defeat the point.
        refreshTokenRepository.revokeAllForUser(userId, Instant.now());
        // And any emailed reset link still outstanding, so it cannot undo this.
        passwordResetTokenRepository.retireAllForUser(userId, Instant.now());

        log.info("Password changed for user {}; all sessions revoked", userId);
    }

    // =====================================================================
    // Current user
    // =====================================================================

    @Transactional(readOnly = true)
    public AuthenticatedUserResponse currentUser(UserPrincipal principal) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new AuthenticationFailedException("Account not found"));

        School school = user.isPlatformUser()
                ? null
                : schoolRepository.findById(user.getSchoolId()).orElse(null);

        return toResponse(user, school);
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    private LoginResponse issueTokens(User user, School school, String ipAddress, String userAgent) {
        String accessToken = jwtService.issueAccessToken(
                user.getId(), user.getUuid(), user.getSchoolId(), user.roleCodes());

        String rawRefreshToken = jwtService.generateRefreshToken();
        refreshTokenRepository.save(new RefreshToken(
                user.getId(),
                jwtService.hashRefreshToken(rawRefreshToken),
                jwtService.refreshTokenExpiry(),
                ipAddress,
                userAgent));

        return LoginResponse.of(
                accessToken,
                rawRefreshToken,
                jwtService.accessTokenTtlSeconds(),
                toResponse(user, school));
    }

    private AuthenticatedUserResponse toResponse(User user, School school) {
        AdminAccessService.Access access = adminAccess.access(user);
        return new AuthenticatedUserResponse(
                user.getUuid(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.fullName(),
                List.copyOf(user.roleCodes()),
                List.copyOf(access.permissions()),
                school == null ? null : school.getUuid(),
                school == null ? null : school.getName(),
                school == null ? null : school.getCurrency(),
                user.isPlatformUser(),
                user.isMustChangePassword(),
                school == null ? null
                        : com.schoolmanagement.common.storage.ImageUpload.apiPath("/settings/school/logo", school.getLogoUrl()),
                staffMembership.isStaffMember(user),
                school != null && school.isDemo(),
                adminAccess.campusUuid(user, access.campusId()),
                leaveDecider.decidesSchoolLeave(user.getSchoolId(), user.roleCodes(), access.permissions()));
    }

    // =====================================================================
    // Exceptions
    // =====================================================================

    /** 401. Wrong credentials, unknown account, or an unusable refresh token. */
    public static class AuthenticationFailedException extends ApiException {
        public AuthenticationFailedException(String message) {
            super(HttpStatus.UNAUTHORIZED, ErrorCode.INVALID_CREDENTIALS, message);
        }
    }

    /** 403. Correct credentials, but the account is not active. */
    public static class AccountSuspendedException extends ApiException {
        public AccountSuspendedException(String message) {
            super(HttpStatus.FORBIDDEN, ErrorCode.ACCOUNT_SUSPENDED, message);
        }
    }

    /** 403. The user is fine, but their school is not. */
    public static class SchoolSuspendedException extends ApiException {
        public SchoolSuspendedException(String message) {
            super(HttpStatus.FORBIDDEN, ErrorCode.SCHOOL_SUSPENDED, message);
        }
    }
}
