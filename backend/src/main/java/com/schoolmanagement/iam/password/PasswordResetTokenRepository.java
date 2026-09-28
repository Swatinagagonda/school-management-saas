package com.schoolmanagement.iam.password;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    /** Links sent to this account since {@code since}: the throttle's count. */
    @Query("SELECT COUNT(t) FROM PasswordResetToken t WHERE t.userId = :userId AND t.createdAt > :since")
    long countIssuedSince(@Param("userId") Long userId, @Param("since") Instant since);

    /**
     * Retires every outstanding link for an account. Called when a new link
     * is sent (only the newest works) and whenever the password changes by
     * any route (an old link must not undo a newer password).
     */
    @Modifying
    @Query("UPDATE PasswordResetToken t SET t.usedAt = :now WHERE t.userId = :userId AND t.usedAt IS NULL")
    int retireAllForUser(@Param("userId") Long userId, @Param("now") Instant now);
}
