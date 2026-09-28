package com.schoolmanagement.portal.dto;

import com.schoolmanagement.exams.ExamType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** A published exam whose result the student has. */
public record PortalExam(
        UUID id,
        String name,
        ExamType examType,
        LocalDate startDate,
        LocalDate endDate,
        Instant publishedAt
) {
}
