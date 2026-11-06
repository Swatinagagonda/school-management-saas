package com.schoolmanagement.exams.dto;

import com.schoolmanagement.exams.ResultOutcome;

import java.util.UUID;

/**
 * One published exam in a student's history, any school year, for their page (owner, 2026-11-06: a former
 * student's marks can still be found). The full marksheet is {@code /results/exams/{examId}/students/...}.
 */
public record StudentExamResult(
        UUID examId,
        String examName,
        String sessionName,
        String className,
        String sectionName,
        UUID sectionId,
        String percentage,
        String grade,
        ResultOutcome outcome
) {
}
