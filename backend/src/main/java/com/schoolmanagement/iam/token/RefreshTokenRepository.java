package com.schoolmanagement.iam.token;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** Lookup is by hash; the raw token never reaches the database. */
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Revokes every active token for a user.
     *
     * <p>Used on logout-everywhere, on password change, and when a revoked
     * token is replayed, which indicates theft.
     */
    @Modifying
    @Query("UPDATE RefreshToken t SET t.revokedAt = :now "
            + "WHERE t.userId = :userId AND t.revokedAt IS NULL")
    int revokeAllForUser(@Param("userId") Long userId, @Param("now") Instant now);

    /** Housekeeping: expired or revoked rows have no further value. */
    @Modifying
    @Query("DELETE FROM RefreshToken t WHERE t.expiresAt < :cutoff OR t.revokedAt IS NOT NULL")
    int deleteExpiredAndRevoked(@Param("cutoff") Instant cutoff);
}
