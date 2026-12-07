package com.schoolmanagement.finance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Students' payment plans (owner, 2026-12-07; V79). */
public interface StudentFeePlanRepository extends JpaRepository<StudentFeePlan, Long> {

    Optional<StudentFeePlan> findByStudentIdAndSessionId(Long studentId, Long sessionId);

    /** For billing a whole cohort in one query. */
    @Query("SELECT DISTINCT p FROM StudentFeePlan p LEFT JOIN FETCH p.parts "
            + "WHERE p.student.id IN :studentIds AND p.session.id = :sessionId")
    List<StudentFeePlan> findForStudents(@Param("studentIds") Collection<Long> studentIds, @Param("sessionId") Long sessionId);
}
