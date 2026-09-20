package com.schoolmanagement.attendance.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The monthly register: students as rows, days as columns (ATT-6).
 *
 * <p>Pivoted in the service rather than in SQL. A SQL pivot needs one column
 * per day of the month, which changes shape between February and March -- a
 * query that has to be rewritten per month is worse than a loop.
 */
public record RegisterResponse(
        UUID sectionId,
        String sectionName,
        LocalDate from,
        LocalDate to,
        List<LocalDate> dates,
        List<RegisterRow> rows,
        /** Working days in the range, after removing holidays. */
        int schoolDays
) {
}
