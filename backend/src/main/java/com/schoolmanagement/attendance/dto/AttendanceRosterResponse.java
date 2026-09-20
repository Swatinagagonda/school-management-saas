package com.schoolmanagement.attendance.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The marking screen for one section on one date, pre-filled with whatever has
 * already been marked (ATT-3).
 *
 * <p>{@code markable} and {@code blockedReason} are computed server-side so the
 * UI does not re-implement the holiday and future-date rules and drift from
 * them. The server enforces them regardless; this only lets the screen explain
 * itself before the teacher types anything.
 */
public record AttendanceRosterResponse(
        UUID sectionId,
        String sectionName,
        LocalDate date,
        boolean alreadyMarked,
        boolean markable,
        String blockedReason,
        boolean overridable,
        List<AttendanceRosterEntry> students
) {
}
