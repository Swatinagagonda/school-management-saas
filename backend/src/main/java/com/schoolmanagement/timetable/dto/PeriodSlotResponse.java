package com.schoolmanagement.timetable.dto;

import java.time.LocalTime;
import java.util.UUID;

/**
 * A bell-schedule row as the API returns it.
 *
 * @param displayName what a grid header shows, resolved once here rather than
 *                    re-derived in every client
 * @param inUse       whether any timetable entry references this slot; the UI
 *                    uses it to explain why deleting is refused before the
 *                    user tries
 */
public record PeriodSlotResponse(
        UUID id,
        short periodNumber,
        String label,
        String displayName,
        LocalTime startTime,
        LocalTime endTime,
        boolean breakSlot,
        UUID campusId,
        String campusName,
        boolean inUse
) {
}
