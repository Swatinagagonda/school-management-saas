package com.schoolmanagement.exams.dto;

import java.util.List;

/** A ready-made scale, shown to the school before it applies it. */
public record GradingPresetResponse(
        String code,
        String name,
        String description,
        List<GradeBandResponse> bands
) {
}
