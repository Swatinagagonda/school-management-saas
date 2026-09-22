package com.schoolmanagement.timetable;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link PeriodSlot}.
 *
 * <p>Tenant filtering is automatic: no method mentions school_id and none
 * needs to. Hibernate's {@code @TenantId} adds the predicate and a PostgreSQL
 * policy enforces it independently.
 */
public interface PeriodSlotRepository extends JpaRepository<PeriodSlot, Long> {

    Optional<PeriodSlot> findByUuid(UUID uuid);

    /**
     * The whole bell schedule, in bell order.
     *
     * <p>Ordered by time rather than by {@code period_number}: the numbers are
     * a label the school chooses and a break may sit between 2 and 3 without
     * having a number of its own. The clock is the thing that is actually
     * ordered.
     */
    @Query("SELECT p FROM PeriodSlot p LEFT JOIN FETCH p.campus "
            + "ORDER BY p.startTime ASC, p.periodNumber ASC")
    List<PeriodSlot> findSchedule();

    /**
     * The slots that apply to a campus: its own, plus the school-wide ones.
     *
     * <p>A campus with its own bell times uses them; one without falls back to
     * the school's. Both are returned so the service can decide, because
     * "which schedule applies here?" is a rule, not a query.
     */
    @Query("SELECT p FROM PeriodSlot p LEFT JOIN FETCH p.campus "
            + "WHERE p.campus IS NULL OR p.campus.id = :campusId "
            + "ORDER BY p.startTime ASC, p.periodNumber ASC")
    List<PeriodSlot> findForCampus(@Param("campusId") Long campusId);

    long countByCampusIsNull();
}
