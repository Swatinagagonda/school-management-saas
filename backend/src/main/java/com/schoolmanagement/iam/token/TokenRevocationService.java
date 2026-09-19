package com.schoolmanagement.iam.token;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Revokes refresh tokens in a transaction of their own.
 *
 * <p><strong>Why this is a separate bean, and why REQUIRES_NEW.</strong>
 *
 * <p>When a revoked refresh token is replayed we must do two things: revoke
 * every token in that user's chain, and reject the request. Doing both inside
 * one transaction does not work, because Spring rolls back on a
 * RuntimeException -- so throwing the rejection <em>undoes the revocation</em>,
 * and the attacker's stolen token keeps working. That bug is invisible in
 * normal use and was caught only by testing the replay path explicitly.
 *
 * <p>{@code REQUIRES_NEW} suspends the caller's transaction and commits this
 * work independently, so the revocation survives the exception that follows.
 *
 * <p>It must live on a <em>different bean</em>: Spring's transaction support
 * works through a proxy, so a method calling another method on {@code this}
 * bypasses the proxy entirely and the annotation is silently ignored.
 */
@Service
public class TokenRevocationService {

    private static final Logger log = LoggerFactory.getLogger(TokenRevocationService.class);

    private final RefreshTokenRepository refreshTokenRepository;

    public TokenRevocationService(RefreshTokenRepository refreshTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
    }

    /**
     * Revokes every active refresh token for a user, committing immediately.
     *
     * @return how many tokens were revoked
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int revokeAllSessionsNow(Long userId, String reason) {
        int revoked = refreshTokenRepository.revokeAllForUser(userId, Instant.now());
        log.warn("Revoked {} session(s) for user {}: {}", revoked, userId, reason);
        return revoked;
    }
}
