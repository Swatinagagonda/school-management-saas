package com.schoolmanagement.people.guardian;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StudentGuardianRepository extends JpaRepository<StudentGuardian, Long> {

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
}
