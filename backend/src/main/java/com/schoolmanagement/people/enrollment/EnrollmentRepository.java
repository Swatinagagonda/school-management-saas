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

    /** Where each of these students sits now: one query for a whole list page. */
    @Query("SELECT e FROM Enrollment e JOIN FETCH e.schoolClass JOIN FETCH e.section "
            + "WHERE e.student.id IN :studentIds AND e.session.current = TRUE "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED")
    List<Enrollment> findCurrentForStudents(@Param("studentIds") List<Long> studentIds);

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

    /** {@link #countOccupiedSeats} for every section at once: section id, count. */
    @Query("SELECT e.section.id, COUNT(e) FROM Enrollment e WHERE e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED "
            + "GROUP BY e.section.id")
    List<Object[]> countOccupiedSeatsBySection(@Param("sessionId") Long sessionId);

    /** Guards deletion: a class or section with history cannot be removed. */
    boolean existsBySchoolClassId(Long classId);

    boolean existsBySectionId(Long sectionId);

    @Query("SELECT COUNT(e) FROM Enrollment e WHERE e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED")
    long countEnrolledInSession(@Param("sessionId") Long sessionId);

    /**
     * Enrolled students who had joined by {@code lastDay} (owner, 2026-12-26): the "bills not made yet"
     * reminder counts only them, so a month before anyone joined is not flagged.
     */
    @Query("SELECT COUNT(e) FROM Enrollment e WHERE e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED "
            + "AND (e.student.admissionDate IS NULL OR e.student.admissionDate <= :lastDay)")
    long countEnrolledJoinedBy(@Param("sessionId") Long sessionId, @Param("lastDay") java.time.LocalDate lastDay);

    /** Enrolled students in one class, for exam marks-entry progress. */
    @Query("SELECT COUNT(e) FROM Enrollment e "
            + "WHERE e.schoolClass.id = :classId AND e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED")
    long countEnrolledInClass(@Param("classId") Long classId,
                              @Param("sessionId") Long sessionId);

    /**
     * Every enrolled student in a session, with student and class fetched.
     *
     * <p>Bulk fee generation walks this list once and must not trigger a query
     * per student for the name or the class -- at 800 students that is 1,600
     * extra round trips inside one transaction.
     */
    @Query("SELECT e FROM Enrollment e JOIN FETCH e.student JOIN FETCH e.schoolClass "
            + "WHERE e.session.id = :sessionId "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED "
            + "ORDER BY e.schoolClass.displayOrder, e.student.firstName")
    List<Enrollment> findEnrolledInSession(@Param("sessionId") Long sessionId);
}
