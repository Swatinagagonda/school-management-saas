package com.schoolmanagement.messaging;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant-filtered, as every repository of a {@code TenantAware} entity. */
public interface OutboxMessageRepository extends JpaRepository<OutboxMessage, Long> {

    boolean existsByDedupeKey(String dedupeKey);

    Optional<OutboxMessage> findByUuid(UUID uuid);

    /**
     * Queued and due, oldest first, locked for this sender. SKIP LOCKED (the
     * -2 lock timeout) lets a second sender take the next rows instead of
     * waiting on these.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("SELECT m FROM OutboxMessage m WHERE m.status = com.schoolmanagement.messaging.OutboxStatus.QUEUED "
            + "AND m.sendAfter <= :now ORDER BY m.sendAfter, m.id")
    List<OutboxMessage> findDue(@Param("now") Instant now, Pageable page);

    /** Messages handed to a provider since {@code since}: the daily cap's count. */
    @Query("SELECT COUNT(m) FROM OutboxMessage m WHERE m.handedOverAt >= :since")
    long countHandedOverSince(@Param("since") Instant since);

    /**
     * Back to the queue: a message left SENDING by a sender that stopped
     * (a restart mid-send) before it could record the outcome.
     */
    @Modifying
    @Query("UPDATE OutboxMessage m SET m.status = com.schoolmanagement.messaging.OutboxStatus.QUEUED "
            + "WHERE m.status = com.schoolmanagement.messaging.OutboxStatus.SENDING AND m.handedOverAt < :before")
    int requeueStuck(@Param("before") Instant before);

    @Query("SELECT m FROM OutboxMessage m WHERE (:status IS NULL OR m.status = :status) "
            + "AND (:alert IS NULL OR m.alert = :alert) "
            + "AND m.createdAt >= :from AND m.createdAt < :to")
    Page<OutboxMessage> search(@Param("status") OutboxStatus status, @Param("alert") ParentAlert alert,
                               @Param("from") Instant from, @Param("to") Instant to, Pageable page);

    @Query("SELECT COUNT(m) FROM OutboxMessage m WHERE m.handedOverAt >= :from AND m.handedOverAt < :to "
            + "AND m.status IN (com.schoolmanagement.messaging.OutboxStatus.SENT, "
            + "com.schoolmanagement.messaging.OutboxStatus.TEST)")
    long countDeliveredBetween(@Param("from") Instant from, @Param("to") Instant to);
}
