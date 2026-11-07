package com.schoolmanagement.exams;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ExamStudentRemarkRepository extends JpaRepository<ExamStudentRemark, Long> {

    List<ExamStudentRemark> findByExamId(Long examId);

    Optional<ExamStudentRemark> findByExamIdAndStudentId(Long examId, Long studentId);
}
