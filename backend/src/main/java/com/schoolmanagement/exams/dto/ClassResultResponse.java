package com.schoolmanagement.exams.dto;

import java.util.List;
import java.util.UUID;

/** Every student's result for one class in one exam, ranked. */
public record ClassResultResponse(
        UUID examId,
        String examName,
        String className,
        String sectionName,
        boolean published,
        int studentCount,
        int passedCount,
        String classAverage,
        String highestPercentage,
        List<StudentResultResponse> results
) {
}
