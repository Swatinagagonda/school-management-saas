package com.schoolmanagement.iam.password;

import com.schoolmanagement.common.error.ApiException;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ErrorCode;
import com.schoolmanagement.iam.token.RefreshTokenRepository;
import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.iam.user.UserRepository;
import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.school.SchoolRepository;
import com.schoolmanagement.security.CurrentUser;
import com.schoolmanagement.security.StudentAccountStanding;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

/**
 * Getting back into an account without the password.
 *
 * <p>Two routes, deliberately independent:
 *
 * <ul>
 *   <li><strong>Self-service, by email</strong> ({@link #requestReset},
 *       {@link #resetWithLink}). A one-time link, valid for a short time, sent
 *       to the account's address. Works once email is configured.</li>
 *   <li><strong>The school office</strong> ({@link #setTemporaryPassword}).
 *       An administrator sets a temporary password the owner must replace at
 *       their next sign-in. Works today, with no email at all.</li>
 * </ul>
 *
 * <h2>What the email route never reveals</h2>
 *
 * A request answers the same way whether or not the address has an account,
 * and the email is sent on another thread, so neither the response nor its
 * timing says which addresses exist. Links are stored only as hashes, work
 * once, expire, and are retired by any later password change.
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final SchoolRepository schoolRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetMailer mailer;
    private final PasswordResetProperties properties;
    private final StudentAccountStanding studentAccountStanding;
    private final CurrentUser currentUser;
    private final TransactionTemplate transactionTemplate;
    private final TaskExecutor mailExecutor;
    private final TaskExecutor workExecutor;

    public PasswordResetService(UserRepository userRepository,
                                SchoolRepository schoolRepository,
                                PasswordResetTokenRepository tokenRepository,
                                RefreshTokenRepository refreshTokenRepository,
                                PasswordEncoder passwordEncoder,
                                PasswordResetMailer mailer,
                                PasswordResetProperties properties,
                                StudentAccountStanding studentAccountStanding,
                                CurrentUser currentUser,
                                TransactionTemplate transactionTemplate,
                                @Qualifier("passwordResetMailExecutor") TaskExecutor mailExecutor,
                                @Qualifier("passwordResetWorkExecutor") TaskExecutor workExecutor) {
        this.userRepository = userRepository;
        this.schoolRepository = schoolRepository;
        this.tokenRepository = tokenRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailer = mailer;
        this.properties = properties;
        this.studentAccountStanding = studentAccountStanding;
        this.currentUser = currentUser;
        this.transactionTemplate = transactionTemplate;
        this.mailExecutor = mailExecutor;
        this.workExecutor = workExecutor;
    }

    // =====================================================================
    // Self-service: request a link
    // =====================================================================

    /**
     * Sends a reset link to every usable account at this address.
     *
     * <p>Email is unique per school, not globally, so one person can hold
     * accounts at two schools under one address. Each gets its own link,
     * naming its school; they own the mailbox, so they may have both.
     *
     * <p>Silently does nothing for an unknown address, an inactive account or
     * school, a student who has left, or an account asked for too often.
     * Returns nothing, so the caller cannot tell those cases apart.
     */
    @Transactional(propagation = Propagation.NEVER)
    public void requestReset(String email, String ipAddress) {
        // All of it in the background (before-launch list, item 5): looking
        // the address up and storing a link made a known address answer about
        // 100 ms slower than an unknown one, which told anyone which emails
        // had accounts. Now every request answers at once, the same way.
        try {
            workExecutor.execute(() -> {
                try {
                    issueAndSend(email, ipAddress);
                } catch (RuntimeException e) {
                    log.error("Could not issue a password reset link", e);
                }
            });
        } catch (TaskRejectedException busy) {
            // The queue is full: a flood. Dropped, not waited on, so the
            // answer time still says nothing; the person can ask again.
            log.warn("Password reset request dropped: the reset queue is full");
        }
    }

    private void issueAndSend(String email, String ipAddress) {
        List<PasswordResetMailer.ResetMail> outgoing = transactionTemplate.execute(status -> issueLinks(email, ipAddress));
        if (outgoing == null) {
            return;
        }
        for (PasswordResetMailer.ResetMail mail : outgoing) {
            mailExecutor.execute(() -> {
                try {
                    mailer.send(mail);
                } catch (RuntimeException e) {
                    log.error("Could not send the password reset email for user {}", mail.userId(), e);
                }
            });
        }
    }

    private List<PasswordResetMailer.ResetMail> issueLinks(String email, String ipAddress) {
        List<PasswordResetMailer.ResetMail> outgoing = new ArrayList<>();
        Instant now = Instant.now();

        for (User user : userRepository.findAllByEmail(email.trim())) {
            if (!user.getStatus().permitsLogin()) {
                continue;
            }
            School school = null;
            if (!user.isPlatformUser()) {
                school = schoolRepository.findById(user.getSchoolId()).orElse(null);
                if (school == null || !school.permitsLogin() || school.isDemo()) {
                    continue;
                }
            }
            if (!studentAccountStanding.permitsInOwnTransaction(user)) {
                continue;
            }
            if (tokenRepository.countIssuedSince(user.getId(), now.minus(properties.cooldown())) > 0
                    || tokenRepository.countIssuedSince(user.getId(), now.minus(Duration.ofHours(1)))
                    >= properties.maxPerHour()) {
                log.info("Password reset for user {} throttled", user.getId());
                continue;
            }

            // Only the newest link works.
            tokenRepository.retireAllForUser(user.getId(), now);

            String rawToken = newToken();
            tokenRepository.save(new PasswordResetToken(
                    user.getId(), hash(rawToken), now.plus(properties.tokenTtl()), ipAddress));

            outgoing.add(new PasswordResetMailer.ResetMail(
                    user.getId(), user.getEmail(), user.getFirstName(),
                    school == null ? null : school.getName(),
                    properties.frontendBaseUrl() + "/reset-password#token=" + rawToken,
                    properties.tokenTtl().toMinutes()));
            log.info("Password reset link issued for user {}", user.getId());
        }
        return outgoing;
    }

    // =====================================================================
    // Self-service: use a link
    // =====================================================================

    /**
     * Sets a new password from an emailed link.
     *
     * <p>Every failure -- unknown, used, expired, or an account that has
     * since been suspended -- is the same answer, so a link reveals nothing
     * about the account behind it. On success every session is signed out
     * and every other link retired.
     */
    @Transactional
    public void resetWithLink(String rawToken, String newPassword) {
        Instant now = Instant.now();
        PasswordResetToken token = tokenRepository.findByTokenHash(hash(rawToken))
                .filter(candidate -> candidate.isUsable(now))
                .orElseThrow(InvalidResetLinkException::new);

        User user = userRepository.findById(token.getUserId()).orElseThrow(InvalidResetLinkException::new);
        if (!user.getStatus().permitsLogin()) {
            throw new InvalidResetLinkException();
        }
        if (!user.isPlatformUser()) {
            School school = schoolRepository.findById(user.getSchoolId()).orElse(null);
            if (school == null || !school.permitsLogin() || school.isDemo()) {
                throw new InvalidResetLinkException();
            }
        }

        user.completePasswordReset(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        token.markUsed(now);
        tokenRepository.retireAllForUser(user.getId(), now);
        int sessions = refreshTokenRepository.revokeAllForUser(user.getId(), now);

        log.info("Password reset by emailed link for user {}; {} session(s) signed out", user.getId(), sessions);
    }

    // =====================================================================
    // The school office
    // =====================================================================

    /**
     * An administrator's reset: a temporary password the owner must change
     * at their next sign-in.
     *
     * <p>The caller has already found {@code account} within their own school
     * and checked their permission; this is the part every route shares.
     * Not for your own account -- that is what Change password is for, and it
     * asks for the current password.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void setTemporaryPassword(User account, String temporaryPassword) {
        if (account.getId().equals(currentUser.id())) {
            throw new BusinessRuleException("Use Change password to change your own password");
        }

        Instant now = Instant.now();
        account.setTemporaryPassword(passwordEncoder.encode(temporaryPassword));
        userRepository.save(account);

        tokenRepository.retireAllForUser(account.getId(), now);
        int sessions = refreshTokenRepository.revokeAllForUser(account.getId(), now);

        log.info("User {} set a temporary password for user {}; {} session(s) signed out",
                currentUser.id(), account.getId(), sessions);
    }

    /** Any password change retires outstanding links, so an old email cannot undo it. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void retireLinks(Long userId) {
        tokenRepository.retireAllForUser(userId, Instant.now());
    }

    // =====================================================================

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** 400. The link is unknown, used, expired, or its account can no longer sign in. */
    public static class InvalidResetLinkException extends ApiException {
        public InvalidResetLinkException() {
            super(HttpStatus.BAD_REQUEST, ErrorCode.TOKEN_INVALID,
                    "This reset link is invalid or has expired. Please ask for a new one.");
        }
    }
}
