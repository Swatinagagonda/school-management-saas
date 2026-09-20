package com.schoolmanagement.exams;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamScheduleRepository extends JpaRepository<ExamSchedule, Long> {

    Optional<ExamSchedule> findByUuid(UUID uuid);

    /** Every paper in an exam, with class and subject fetched for the grid. */
    @Query("SELECT s FROM ExamSchedule s "
            + "JOIN FETCH s.schoolClass JOIN FETCH s.subject "
            + "WHERE s.exam.id = :examId "
            + "ORDER BY s.schoolClass.displayOrder, s.examDate, s.subject.name")
    List<ExamSchedule> findForExam(@Param("examId") Long examId);

    /** The papers one class sits in an exam: the basis of a marksheet. */
    @Query("SELECT s FROM ExamSchedule s JOIN FETCH s.subject "
            + "WHERE s.exam.id = :examId AND s.schoolClass.id = :classId "
            + "ORDER BY s.subject.name")
    List<ExamSchedule> findForExamAndClass(@Param("examId") Long examId,
                                           @Param("classId") Long classId);

    Optional<ExamSchedule> findByExamIdAndSchoolClassIdAndSubjectId(
            Long examId, Long classId, Long subjectId);

    long countByExamId(Long examId);
}
