package com.schoolmanagement.exams;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link Exam}.
 *
 * <p>Tenant filtering is automatic: no method mentions school_id and none
 * needs to. Hibernate's {@code @TenantId} adds the predicate and a PostgreSQL
 * policy enforces it independently.
 */
public interface ExamRepository extends JpaRepository<Exam, Long> {

    Optional<Exam> findByUuid(UUID uuid);

    @Query("SELECT e FROM Exam e WHERE e.session.id = :sessionId "
            + "ORDER BY e.startDate DESC, e.id DESC")
    List<Exam> findForSession(@Param("sessionId") Long sessionId);

    Optional<Exam> findByNameAndSessionId(String name, Long sessionId);

    /**
     * Published exams a class sat in a session: those with at least one
     * paper scheduled for it. What a family may open results for.
     */
    @Query("SELECT e FROM Exam e WHERE e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.exams.ExamStatus.PUBLISHED "
            + "AND EXISTS (SELECT s.id FROM ExamSchedule s WHERE s.exam = e AND s.schoolClass.id = :classId) "
            + "ORDER BY e.startDate DESC, e.id DESC")
    List<Exam> findPublishedForClass(@Param("sessionId") Long sessionId, @Param("classId") Long classId);
}
