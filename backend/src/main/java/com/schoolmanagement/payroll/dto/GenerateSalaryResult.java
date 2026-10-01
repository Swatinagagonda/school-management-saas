package com.schoolmanagement.payroll.dto;

import java.util.List;
import java.util.UUID;

/**
 * What generating a month did.
 *
 * @param created   new draft slips
 * @param refreshed drafts worked out again from the latest attendance
 * @param locked    slips already issued or paid, left exactly as they were
 * @param skipped   staff who could not be given a slip, and why
 */
public record GenerateSalaryResult(
        String period,
        int created,
        int refreshed,
        int locked,
        List<Skipped> skipped
) {

    public record Skipped(UUID staffId, String name, String reason) {
    }
}
