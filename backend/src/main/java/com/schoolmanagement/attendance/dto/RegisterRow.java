package com.schoolmanagement.attendance.dto;

import java.util.List;
import java.util.UUID;

/** One student's month: a row of the register grid. */
public record RegisterRow(
        UUID studentId,
        String admissionNumber,
        String studentName,
        String rollNumber,
        List<RegisterDayCell> days,
        int presentDays,
        int absentDays,
        int lateDays,
        int halfDays,
        int excusedDays,
        /** Days that count towards the percentage; excludes EXCUSED. */
        int countedDays,
        /** Serialised as a JSON string, like every other decimal in this API. */
        String percentage
) {
}
