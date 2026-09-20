package com.schoolmanagement.exams.dto;

import com.schoolmanagement.exams.ExamStatus;
import com.schoolmanagement.exams.ExamType;

import java.time.LocalDate;
import java.util.UUID;

public record ExamResponse(
        UUID id,
        String name,
        ExamType examType,
        String weightage,
        LocalDate startDate,
        LocalDate endDate,
        ExamStatus status,
        boolean published,
        String publishedAt,
        int paperCount,
        long marksEntered,
        /** Papers x enrolled students: the denominator for entry progress. */
        long marksExpected
) {
}
