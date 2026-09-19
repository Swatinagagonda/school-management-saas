package com.schoolmanagement.iam.token;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.EntityListeners;
import java.time.Instant;

/**
 * A server-side, revocable, rotating refresh token.
 *
 * <p><strong>Why this exists.</strong> A JWT cannot be revoked: once signed it
 * is valid until it expires, full stop. That is an acceptable trade for a
 * 15-minute access token and an unacceptable one for a week-long session. So
 * the long-lived half of the session is an opaque random value recorded here,
 * where it can be revoked.
 *
 * <p><strong>Only the SHA-256 hash is stored.</strong> If this table leaked,
 * the rows could not be replayed as tokens. Same reasoning as password
 * hashing, and the reason plain token storage is a finding in any audit.
 *
 * <p>Does not extend {@code BaseEntity}: these rows are created and revoked by
 * the system, never edited by a user, so {@code updatedBy} and optimistic
 * locking would be noise.
 */
@Entity
@Table(name = "refresh_tokens")
@EntityListeners(AuditingEntityListener.class)
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    /** SHA-256 of the raw token, hex encoded. The raw value is never stored. */
    @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    /**
     * The token issued when this one was used.
     *
     * <p>Makes rotation auditable: presenting a token that already has a
     * successor means the value was captured, so the whole chain is revoked.
     */
    @Column(name = "replaced_by_id")
    private Long replacedById;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RefreshToken() {
        // Required by JPA.
    }

    public RefreshToken(Long userId, String tokenHash, Instant expiresAt,
                        String ipAddress, String userAgent) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.ipAddress = ipAddress;
        this.userAgent = truncate(userAgent);
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 255 ? value : value.substring(0, 255);
    }

    public boolean isExpired() {
        return expiresAt.isBefore(Instant.now());
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    /** Usable only if it is neither expired nor revoked. */
    public boolean isUsable() {
        return !isExpired() && !isRevoked();
    }

    public void revoke() {
        if (this.revokedAt == null) {
            this.revokedAt = Instant.now();
        }
    }

    public void replaceWith(Long newTokenId) {
        revoke();
        this.replacedById = newTokenId;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Long getReplacedById() {
        return replacedById;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Never includes the hash. */
    @Override
    public String toString() {
        return "RefreshToken{id=%s, userId=%s, expiresAt=%s, revoked=%s}"
                .formatted(id, userId, expiresAt, isRevoked());
    }
}
