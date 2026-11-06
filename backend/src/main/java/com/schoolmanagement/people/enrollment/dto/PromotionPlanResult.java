package com.schoolmanagement.people.enrollment.dto;

import java.util.List;

/** What a promotion did: how many moved up, were kept in their class, or passed out; and who was skipped, why. */
public record PromotionPlanResult(
        String toSessionName,
        int movedUp,
        int kept,
        int passedOut,
        List<PromotionResult.Skipped> skipped
) {
}
