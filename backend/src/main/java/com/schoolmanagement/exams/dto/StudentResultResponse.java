package com.schoolmanagement.exams.dto;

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
 * @param sectionRank position within the section; null until published or when
 *                    the student has no countable marks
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
        int subjectsPassed,
        int subjectsFailed,
        int subjectsAbsent,
        Integer sectionRank,
        Integer classRank,
        int sectionSize,
        boolean published
) {
}
