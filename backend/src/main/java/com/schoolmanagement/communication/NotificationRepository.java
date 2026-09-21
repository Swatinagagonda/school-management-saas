package com.schoolmanagement.communication;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link Notification}.
 *
 * <p>Every method is scoped to one user as well as to the tenant. The inbox
 * is the one place in this application where "everything in my school" would
 * be exactly the wrong answer.
 */
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Optional<Notification> findByUuid(UUID uuid);

    @Query("SELECT n FROM Notification n WHERE n.userId = :userId "
            + "ORDER BY n.createdAt DESC, n.id DESC")
    Page<Notification> findInbox(@Param("userId") Long userId, Pageable pageable);

    @Query("SELECT n FROM Notification n WHERE n.userId = :userId AND n.readAt IS NULL "
            + "ORDER BY n.createdAt DESC, n.id DESC")
    Page<Notification> findUnread(@Param("userId") Long userId, Pageable pageable);

    /** NOT-3. Backed by the partial index on (school_id, user_id) WHERE read_at IS NULL. */
    @Query("SELECT COUNT(n) FROM Notification n WHERE n.userId = :userId AND n.readAt IS NULL")
    long countUnread(@Param("userId") Long userId);

    /**
     * Marks every unread notification for one user as read.
     *
     * <p>A bulk UPDATE rather than loading and saving each row: an inbox left
     * alone over a holiday can hold hundreds, and reading them all into memory
     * to set one timestamp is work for nothing.
     *
     * <p>The tenant predicate is written out by hand here. Bulk JPQL updates
     * bypass Hibernate's {@code @TenantId} filter, so this is one of the few
     * queries in the codebase that must say {@code schoolId} itself -- the
     * PostgreSQL policy would still stop a leak, but relying on the last line
     * of defence is not a design.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.readAt = :now, n.updatedAt = :now "
            + "WHERE n.userId = :userId AND n.schoolId = :schoolId AND n.readAt IS NULL")
    int markAllRead(@Param("userId") Long userId,
                    @Param("schoolId") Long schoolId,
                    @Param("now") Instant now);

    long countByUserId(Long userId);
}
