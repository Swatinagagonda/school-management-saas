package com.schoolmanagement.attendance.dto;

import com.schoolmanagement.attendance.AttendanceStatus;

import java.time.LocalDate;

/**
 * One cell of the monthly grid (ATT-6).
 *
 * <p>A null status means no mark exists for that day -- a holiday, a
 * non-working day, or simply a register nobody took. {@code working} tells the
 * UI which of those it is without a second lookup.
 */
public record RegisterDayCell(
        LocalDate date,
        AttendanceStatus status,
        boolean working,
        boolean holiday
) {
}
