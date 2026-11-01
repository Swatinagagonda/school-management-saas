package com.schoolmanagement.exams;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamResultRepository extends JpaRepository<ExamResult, Long> {

    Optional<ExamResult> findByUuid(UUID uuid);

    /**
     * Existing marks for one paper.
     *
     * <p>The grid loads these in one query so a teacher editing one mark sees
     * the other thirty-nine as they already are, rather than a blank sheet
     * that would wipe them on save.
     */
    @Query("SELECT r FROM ExamResult r JOIN FETCH r.student "
            + "WHERE r.examSchedule.id = :scheduleId")
    List<ExamResult> findForSchedule(@Param("scheduleId") Long scheduleId);

    /**
     * Every mark for a set of papers.
     *
     * <p>A class marksheet needs all subjects at once; asking per paper would
     * be one query per subject on a screen that shows them side by side.
     */
    @Query("SELECT r FROM ExamResult r JOIN FETCH r.student JOIN FETCH r.examSchedule s "
            + "JOIN FETCH s.subject "
            + "WHERE r.examSchedule.id IN :scheduleIds")
    List<ExamResult> findForSchedules(@Param("scheduleIds") Collection<Long> scheduleIds);

    /** One student's marks across a whole exam. */
    @Query("SELECT r FROM ExamResult r JOIN FETCH r.examSchedule s JOIN FETCH s.subject "
            + "WHERE r.student.id = :studentId AND s.exam.id = :examId "
            + "ORDER BY s.subject.name")
    List<ExamResult> findForStudentAndExam(@Param("studentId") Long studentId,
                                           @Param("examId") Long examId);

    /** How many marks have been entered for a paper, for progress display. */
    long countByExamScheduleId(Long scheduleId);

    /**
     * Students enrolled in the paper's class who have a mark or are marked absent: the "done" side of the check
     * before publishing. A row for a student no longer enrolled is not counted.
     */
    @Query("SELECT COUNT(r) FROM ExamResult r WHERE r.examSchedule.id = :scheduleId "
            + "AND (r.absent = true OR r.marksObtained IS NOT NULL) "
            + "AND EXISTS (SELECT 1 FROM Enrollment e WHERE e.student = r.student "
            + "AND e.schoolClass = r.examSchedule.schoolClass AND e.session = r.examSchedule.exam.session "
            + "AND e.status = com.schoolmanagement.people.enrollment.EnrollmentStatus.ENROLLED)")
    long countDoneForSchedule(@Param("scheduleId") Long scheduleId);

    @Query("SELECT COUNT(r) FROM ExamResult r WHERE r.examSchedule.exam.id = :examId")
    long countForExam(@Param("examId") Long examId);
}
