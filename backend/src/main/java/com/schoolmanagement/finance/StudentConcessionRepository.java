package com.schoolmanagement.finance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentConcessionRepository extends JpaRepository<StudentConcession, Long> {

    Optional<StudentConcession> findByUuid(UUID uuid);

    @Query("SELECT c FROM StudentConcession c LEFT JOIN FETCH c.feeHead "
            + "WHERE c.student.id = :studentId AND c.session.id = :sessionId")
    List<StudentConcession> findForStudent(@Param("studentId") Long studentId,
                                           @Param("sessionId") Long sessionId);

    /**
     * Concessions for a whole cohort in one query.
     *
     * <p>Bulk generation needs these for hundreds of students at once. Asking
     * per student would be the N+1 that turns a generation run into minutes.
     */
    @Query("SELECT c FROM StudentConcession c LEFT JOIN FETCH c.feeHead "
            + "WHERE c.student.id IN :studentIds AND c.session.id = :sessionId")
    List<StudentConcession> findForStudents(@Param("studentIds") Collection<Long> studentIds,
                                            @Param("sessionId") Long sessionId);

    /**
     * Every discount of a school year, for the discounts list (owner, 2026-12-07). Joined to the student, so a
     * student out of reach (another campus, for an admin of one) leaves their discount out.
     */
    @Query("SELECT c FROM StudentConcession c JOIN FETCH c.student s LEFT JOIN FETCH c.feeHead "
            + "WHERE c.session.id = :sessionId ORDER BY s.firstName, s.lastName")
    List<StudentConcession> findAllForSession(@Param("sessionId") Long sessionId);

    /**
     * Students the late-fee rule must skip on a date: those holding an active
     * concession marked "also exempt from late fee".
     */
    @Query("SELECT DISTINCT c.student.id FROM StudentConcession c "
            + "WHERE c.exemptLateFee = true AND c.validFrom <= :on "
            + "AND (c.validTo IS NULL OR c.validTo >= :on)")
    List<Long> findLateFeeExemptStudentIds(@Param("on") java.time.LocalDate on);
}
