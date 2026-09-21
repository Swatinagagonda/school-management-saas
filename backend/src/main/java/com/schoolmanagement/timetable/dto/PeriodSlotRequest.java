package com.schoolmanagement.timetable.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;
import java.util.UUID;

/**
 * One row of the bell schedule (TTB-1).
 *
 * @param campusId null means the slot applies to the whole school
 * @param label    "Morning break", "Assembly"; null falls back to "Period N"
 */
public record PeriodSlotRequest(
        @NotNull(message = "Period number is required")
        @Min(value = 1, message = "Period number must be at least 1")
        @Max(value = 20, message = "Period number cannot exceed 20") Short periodNumber,

        @Size(max = 40, message = "Label cannot exceed 40 characters") String label,

        @NotNull(message = "Start time is required") LocalTime startTime,

        @NotNull(message = "End time is required") LocalTime endTime,

        boolean breakSlot,

        UUID campusId
) {
}
