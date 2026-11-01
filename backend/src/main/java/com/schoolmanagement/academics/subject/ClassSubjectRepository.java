package com.schoolmanagement.academics.subject;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClassSubjectRepository extends JpaRepository<ClassSubject, Long> {

    /** The curriculum for one class in one session, subjects fetched eagerly. */
    @Query("SELECT cs FROM ClassSubject cs JOIN FETCH cs.subject "
            + "WHERE cs.schoolClass.id = :classId AND cs.session.id = :sessionId "
            + "ORDER BY cs.subject.name")
    List<ClassSubject> findByClassAndSession(@Param("classId") Long classId,
                                             @Param("sessionId") Long sessionId);

    Optional<ClassSubject> findBySchoolClassIdAndSubjectIdAndSessionId(
            Long classId, Long subjectId, Long sessionId);

    long countBySubjectId(Long subjectId);

    /** Classes studying a subject in one school year: the Subjects page's "studied by N classes". */
    long countBySubjectIdAndSessionId(Long subjectId, Long sessionId);
}
