package com.schoolmanagement.people.enrollment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    Optional<Enrollment> findByUuid(UUID uuid);

    /** The one enrolment a student has for a session, if any. */
    Optional<Enrollment> findByStudentIdAndSessionId(Long studentId, Long sessionId);

    List<Enrollment> findByStudentIdOrderByEnrolledOnDesc(Long studentId);

    /**
     * Students in a section for a session.
     *
     * <p>The register in Phase 9 is built from this, so the student is fetched
     * in the same query rather than one per row.
     */
    @Query("SELECT e FROM Enrollment e JOIN FETCH e.student "
            + "WHERE e.section.id = :sectionId AND e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED "
            + "ORDER BY e.rollNumber NULLS LAST, e.student.firstName")
    List<Enrollment> findEnrolledInSection(@Param("sectionId") Long sectionId,
                                           @Param("sessionId") Long sessionId);

    /**
     * How many seats a section currently occupies.
     *
     * <p>A COUNT, not findAll().size(): capacity is checked on every single
     * enrolment, and loading the whole register to count it would be absurd.
     */
    @Query("SELECT COUNT(e) FROM Enrollment e WHERE e.section.id = :sectionId "
            + "AND e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED")
    long countOccupiedSeats(@Param("sectionId") Long sectionId, @Param("sessionId") Long sessionId);

    /** Guards deletion: a class or section with history cannot be removed. */
    boolean existsBySchoolClassId(Long classId);

    boolean existsBySectionId(Long sectionId);

    @Query("SELECT COUNT(e) FROM Enrollment e WHERE e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED")
    long countEnrolledInSession(@Param("sessionId") Long sessionId);
}
