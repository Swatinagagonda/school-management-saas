package com.schoolmanagement.exams.dto;

import com.schoolmanagement.exams.ResultOutcome;

import java.util.List;
import java.util.UUID;

/**
 * One student's whole result for an exam (EXM-5, EXM-7).
 *
 * <p>Every figure here is <strong>derived on read</strong> from exam_results.
 * Nothing is stored. Storing totals would mean invalidating them on each marks
 * edit, and a marksheet that disagrees with the marks it came from is the
 * worst failure this module could have.
 *
 * @param passed      true exactly when {@code outcome} is PASS
 * @param outcome     the one rule for pass, fail, incomplete or no marks
 *                    ({@link ResultOutcome}); every screen and printout reads it
 * @param sectionRank position within the section; null when the student has
 *                    no countable marks or the result is incomplete
 * @param classRank   position within the whole class
 */
public record StudentResultResponse(
        UUID studentId,
        String studentName,
        String admissionNumber,
        String className,
        String sectionName,
        String examName,
        List<SubjectResultResponse> subjects,
        String totalMarks,
        String totalMaxMarks,
        String percentage,
        String grade,
        boolean passed,
        ResultOutcome outcome,
        int subjectsPassed,
        int subjectsFailed,
        int subjectsAbsent,
        Integer sectionRank,
        Integer classRank,
        int sectionSize,
        boolean published
) {
}
