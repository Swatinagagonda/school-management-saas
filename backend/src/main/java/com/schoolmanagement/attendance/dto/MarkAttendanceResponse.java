package com.schoolmanagement.attendance.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * The outcome of submitting a register.
 *
 * <p>{@code created} and {@code updated} are reported separately because they
 * are how ATT-3 is observable from outside: submitting the same register twice
 * must show all-created then all-updated, never created twice.
 */
public record MarkAttendanceResponse(
        UUID sectionId,
        LocalDate date,
        int created,
        int updated,
        int present,
        int absent,
        int late,
        int halfDay,
        int excused,
        /** Absences a guardian should hear about, when the school enables it (ATT-8). */
        int notifiableAbsences
) {
}
