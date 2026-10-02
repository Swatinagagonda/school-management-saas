package com.schoolmanagement.people.guardian;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StudentGuardianRepository extends JpaRepository<StudentGuardian, Long> {

    /**
     * Parents of active students, and how many of them can sign in to the
     * portal: { guardians, with an active login }. A parent of two children
     * counts once.
     */
    @Query("SELECT COUNT(DISTINCT g.id), "
            + "COUNT(DISTINCT CASE WHEN u.status = com.schoolmanagement.iam.user.UserStatus.ACTIVE THEN g.id END) "
            + "FROM StudentGuardian sg JOIN sg.guardian g JOIN sg.student s LEFT JOIN g.user u "
            + "WHERE g.deletedAt IS NULL AND s.deletedAt IS NULL "
            + "AND s.status = com.schoolmanagement.people.student.StudentStatus.ACTIVE")
    List<Object[]> countParentsOfActiveStudents();

    /**
     * Guardians of one student, with the guardian fetched in the same query.
     *
     * <p>The join fetch matters: the student detail screen shows every
     * guardian, so lazy loading would mean one extra query per guardian.
     */
    @Query("SELECT sg FROM StudentGuardian sg JOIN FETCH sg.guardian "
            + "WHERE sg.student.id = :studentId ORDER BY sg.primary DESC")
    List<StudentGuardian> findByStudentId(@Param("studentId") Long studentId);

    Optional<StudentGuardian> findByStudentIdAndGuardianId(Long studentId, Long guardianId);

    /**
     * Guardians for MANY students in a single query.
     *
     * <p>The list screen needs one contact per row. Asking per student would
     * be one query per row -- the N+1 problem, on the most-visited screen in
     * the product. This fetches the whole page's guardians at once.
     */
    @Query("SELECT sg FROM StudentGuardian sg JOIN FETCH sg.guardian "
            + "WHERE sg.student.id IN :studentIds")
    List<StudentGuardian> findAllByStudentIdIn(@Param("studentIds") List<Long> studentIds);

    @Query("SELECT sg FROM StudentGuardian sg WHERE sg.student.id = :studentId AND sg.primary = true")
    Optional<StudentGuardian> findPrimaryForStudent(@Param("studentId") Long studentId);

    long countByGuardianId(Long guardianId);

    /** The children of several guardians at once, for the sibling match list. */
    @Query("SELECT sg FROM StudentGuardian sg JOIN FETCH sg.student s JOIN FETCH sg.guardian g "
            + "WHERE g.id IN :guardianIds AND s.deletedAt IS NULL ORDER BY s.firstName, s.lastName")
    List<StudentGuardian> findAllByGuardianIdIn(@Param("guardianIds") List<Long> guardianIds);

    // =====================================================================
    // Portal: the only two ways a parent reaches a child
    // =====================================================================

    /**
     * The children a portal account may see: linked to the guardian whose
     * login it is, with {@code portal_access} switched on, neither side
     * archived.
     *
     * <p>Starts from the account, never from a child id, so there is nothing
     * in a request that could widen it. Tenant-filtered by Hibernate and by
     * row-level security like every other query here.
     */
    @Query("SELECT sg FROM StudentGuardian sg JOIN FETCH sg.student s JOIN FETCH sg.guardian g "
            + "WHERE g.user.id = :userId AND sg.portalAccess = TRUE "
            + "AND s.deletedAt IS NULL AND g.deletedAt IS NULL "
            + "ORDER BY s.firstName, s.lastName, s.id")
    List<StudentGuardian> findPortalChildren(@Param("userId") Long userId);

    /**
     * One child, only if this account may see them.
     *
     * <p>Every condition of {@link #findPortalChildren} plus the requested id,
     * in one query, so "not yours", "access off", "archived", "another
     * school's" and "no such child" are the same empty result -- there is no
     * second query whose presence or absence could tell them apart.
     */
    @Query("SELECT sg FROM StudentGuardian sg JOIN FETCH sg.student s JOIN FETCH sg.guardian g "
            + "WHERE g.user.id = :userId AND s.uuid = :childId AND sg.portalAccess = TRUE "
            + "AND s.deletedAt IS NULL AND g.deletedAt IS NULL")
    Optional<StudentGuardian> findPortalChild(@Param("userId") Long userId,
                                              @Param("childId") java.util.UUID childId);
}
