package com.schoolmanagement.finance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Who takes which optional fee (owner, 2026-12-07; V78). */
public interface StudentOptionalFeeRepository extends JpaRepository<StudentOptionalFee, Long> {

    /** The students taking one optional fee this school year, by name. */
    @Query("SELECT o FROM StudentOptionalFee o JOIN FETCH o.student s "
            + "WHERE o.session.id = :sessionId AND o.feeHead.id = :headId ORDER BY s.firstName, s.lastName")
    List<StudentOptionalFee> findTaking(@Param("sessionId") Long sessionId, @Param("headId") Long headId);

    Optional<StudentOptionalFee> findByStudentIdAndSessionIdAndFeeHeadId(Long studentId, Long sessionId, Long feeHeadId);

    /** For billing a whole cohort in one query: every choice of these students this school year. */
    @Query("SELECT o FROM StudentOptionalFee o WHERE o.student.id IN :studentIds AND o.session.id = :sessionId")
    List<StudentOptionalFee> findForStudents(@Param("studentIds") Collection<Long> studentIds,
                                             @Param("sessionId") Long sessionId);

    /** How many students take each optional fee this school year: fee head id, count. */
    @Query("SELECT o.feeHead.id, COUNT(o) FROM StudentOptionalFee o WHERE o.session.id = :sessionId GROUP BY o.feeHead.id")
    List<Object[]> countByHead(@Param("sessionId") Long sessionId);
}
