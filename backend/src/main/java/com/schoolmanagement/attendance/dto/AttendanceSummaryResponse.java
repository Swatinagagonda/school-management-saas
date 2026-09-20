package com.schoolmanagement.attendance.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * One student's attendance over a date range (ATT-7).
 *
 * @param percentage       weighted: a half day counts 0.5, and EXCUSED days are
 *                         excluded from both sides so authorised leave neither
 *                         rewards nor punishes
 * @param belowMinimum     against the school's configured threshold; advisory only
 */
public record AttendanceSummaryResponse(
        UUID studentId,
        String studentName,
        String admissionNumber,
        LocalDate from,
        LocalDate to,
        int presentDays,
        int absentDays,
        int lateDays,
        int halfDays,
        int excusedDays,
        int countedDays,
        String percentage,
        String minimumPercentage,
        boolean belowMinimum
) {
}
