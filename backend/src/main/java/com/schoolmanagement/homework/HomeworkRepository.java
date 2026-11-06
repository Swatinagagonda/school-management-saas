package com.schoolmanagement.homework;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HomeworkRepository extends JpaRepository<Homework, Long> {

    Optional<Homework> findByUuid(UUID uuid);

    /** Homework due on one day this year, for the evening message. */
    @Query("SELECT h FROM Homework h JOIN FETCH h.subject WHERE h.session.id = :sessionId AND h.dueOn = :dueOn "
            + "ORDER BY h.subject.name")
    List<Homework> findDueOn(@Param("sessionId") Long sessionId, @Param("dueOn") java.time.LocalDate dueOn);

    @Query("SELECT h FROM Homework h JOIN FETCH h.subject JOIN FETCH h.schoolClass JOIN FETCH h.postedBy "
            + "WHERE h.session.id = :sessionId AND h.postedBy.id = :staffId ORDER BY h.dueOn DESC, h.id DESC")
    List<Homework> findPostedBy(@Param("sessionId") Long sessionId, @Param("staffId") Long staffId);

    @Query("SELECT h FROM Homework h JOIN FETCH h.subject JOIN FETCH h.schoolClass JOIN FETCH h.postedBy "
            + "WHERE h.session.id = :sessionId AND EXISTS (SELECT 1 FROM HomeworkSection s WHERE s.homework = h "
            + "AND s.section.id IN :sectionIds) ORDER BY h.dueOn DESC, h.id DESC")
    List<Homework> findForSections(@Param("sessionId") Long sessionId, @Param("sectionIds") Collection<Long> sectionIds);
}
