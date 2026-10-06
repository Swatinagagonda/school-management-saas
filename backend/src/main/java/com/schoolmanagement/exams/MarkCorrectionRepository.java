package com.schoolmanagement.exams;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MarkCorrectionRepository extends JpaRepository<MarkCorrection, Long> {

    /** An exam's corrections, oldest first, with the paper and student fetched. */
    @Query("SELECT c FROM MarkCorrection c JOIN FETCH c.examResult r JOIN FETCH r.examSchedule s "
            + "JOIN FETCH s.subject JOIN FETCH r.student WHERE c.exam.id = :examId ORDER BY c.correctedAt, c.id")
    List<MarkCorrection> findForExam(@Param("examId") Long examId);
}
