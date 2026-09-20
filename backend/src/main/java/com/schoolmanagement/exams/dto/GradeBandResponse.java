package com.schoolmanagement.exams.dto;

import java.util.UUID;

public record GradeBandResponse(
        UUID id,
        String grade,
        String minPercentage,
        String maxPercentage,
        String gradePoint,
        String remarks,
        boolean passing
) {
}
