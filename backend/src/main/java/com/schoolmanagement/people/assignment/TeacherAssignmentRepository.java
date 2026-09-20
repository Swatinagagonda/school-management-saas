package com.schoolmanagement.people.assignment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TeacherAssignmentRepository extends JpaRepository<TeacherAssignment, Long> {

    Optional<TeacherAssignment> findByUuid(UUID uuid);

    List<TeacherAssignment> findByStaffIdAndSessionId(Long staffId, Long sessionId);

    List<TeacherAssignment> findBySectionIdAndSessionId(Long sectionId, Long sessionId);

    /** At most one teacher per subject per section per session. */
    Optional<TeacherAssignment> findBySectionIdAndSubjectIdAndSessionId(
            Long sectionId, Long subjectId, Long sessionId);

    /**
     * THE authorisation query.
     *
     * <p>Phase 9 calls this to answer "may this teacher mark this register?"
     * and Phase 11 for "may they enter these marks?". It runs on every such
     * request, which is why teacher_assignments is indexed on
     * (staff_id, session_id).
     */
    @Query("SELECT COUNT(a) > 0 FROM TeacherAssignment a "
            + "WHERE a.staff.id = :staffId AND a.section.id = :sectionId "
            + "AND a.session.id = :sessionId")
    boolean teachesSection(@Param("staffId") Long staffId,
                           @Param("sectionId") Long sectionId,
                           @Param("sessionId") Long sessionId);

    /**
     * Whether a teacher is assigned a specific SUBJECT in a section.
     *
     * <p>Stricter than {@link #teachesSection}, and deliberately so. Marks are
     * subject expertise: the class teacher of Grade 5 A has no business
     * entering its Physics results unless they teach Physics to that section.
     * Phase 11 calls this before accepting a marks grid.
     */
    @Query("SELECT COUNT(a) > 0 FROM TeacherAssignment a "
            + "WHERE a.staff.id = :staffId AND a.section.id = :sectionId "
            + "AND a.subject.id = :subjectId AND a.session.id = :sessionId")
    boolean teachesSubjectInSection(@Param("staffId") Long staffId,
                                    @Param("sectionId") Long sectionId,
                                    @Param("subjectId") Long subjectId,
                                    @Param("sessionId") Long sessionId);

    long countByStaffId(Long staffId);

    long countBySubjectId(Long subjectId);
}
