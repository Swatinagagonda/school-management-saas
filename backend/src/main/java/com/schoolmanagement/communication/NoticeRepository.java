package com.schoolmanagement.communication;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link Notice}.
 *
 * <p>No method mentions {@code school_id}: {@link Notice} extends
 * {@code TenantAware}, so Hibernate adds the predicate and a PostgreSQL policy
 * enforces the same rule independently.
 */
public interface NoticeRepository extends JpaRepository<Notice, Long> {

    Optional<Notice> findByUuid(UUID uuid);

    @Query("SELECT n FROM Notice n "
            + "LEFT JOIN FETCH n.targetClass "
            + "LEFT JOIN FETCH n.targetSection "
            + "WHERE (:status IS NULL OR n.status = :status) "
            + "ORDER BY n.pinned DESC, n.publishFrom DESC NULLS LAST, n.id DESC")
    Page<Notice> findForBoard(@Param("status") NoticeStatus status, Pageable pageable);

    /**
     * The notices that are live right now (NOT-2).
     *
     * <p>The window is evaluated in SQL rather than by filtering in Java so
     * that an expired notice never travels over the wire at all. Pinned first,
     * then newest -- which is how every notice board in a school actually
     * works.
     */
    @Query("SELECT n FROM Notice n "
            + "LEFT JOIN FETCH n.targetClass "
            + "LEFT JOIN FETCH n.targetSection "
            + "WHERE n.status = com.schoolmanagement.communication.NoticeStatus.PUBLISHED "
            + "AND (n.publishFrom IS NULL OR n.publishFrom <= :moment) "
            + "AND (n.publishUntil IS NULL OR n.publishUntil > :moment) "
            + "ORDER BY n.pinned DESC, n.publishFrom DESC, n.id DESC")
    List<Notice> findCurrent(@Param("moment") Instant moment);

    long countByStatus(NoticeStatus status);
}
