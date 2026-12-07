package com.schoolmanagement.finance.dto;

import java.util.List;
import java.util.UUID;

public record FeeStructureResponse(
        UUID id,
        String name,
        UUID classId,
        String className,
        UUID campusId,
        String campusName,
        boolean active,
        List<FeeStructureItemResponse> items,
        /** Sum of the monthly items, as a quick sanity figure for the screen. */
        String monthlyTotal,
        /** The amounts are for the whole year, billed by each student's plan (owner, 2026-12-07). */
        boolean amountsYearly,
        /** On a yearly list: the year's total, one-time items included. */
        String yearlyTotal
) {
}
