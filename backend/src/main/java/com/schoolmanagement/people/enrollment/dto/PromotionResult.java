package com.schoolmanagement.people.enrollment.dto;

import java.util.List;
import java.util.UUID;

/**
 * What a promotion did. Skips are listed by name with the reason, because the
 * office has to act on each one (already placed next year, left the school).
 */
public record PromotionResult(
        String toSessionName,
        String toSectionName,
        int promoted,
        List<Skipped> skipped
) {
    public record Skipped(UUID studentId, String studentName, String reason) {
    }
}
