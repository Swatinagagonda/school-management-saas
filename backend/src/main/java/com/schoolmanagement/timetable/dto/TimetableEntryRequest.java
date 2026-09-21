package com.schoolmanagement.timetable.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * One cell of the weekly grid (TTB-2).
 *
 * <p>No session id: an entry always belongs to the school's current session,
 * for the same reason enrolment, invoicing and exams do. Letting a client name
 * the session would put editing a closed year one request away.
 *
 * @param dayOfWeek ISO-8601: 1 = Monday .. 7 = Sunday
 * @param staffId   null schedules the subject without naming a teacher yet
 */
public record TimetableEntryRequest(
        @NotNull(message = "Section is required") UUID sectionId,

        @NotNull(message = "Day is required")
        @Min(value = 1, message = "Day must be between 1 (Monday) and 7 (Sunday)")
        @Max(value = 7, message = "Day must be between 1 (Monday) and 7 (Sunday)") Short dayOfWeek,

        @NotNull(message = "Period is required") UUID periodSlotId,

        @NotNull(message = "Subject is required") UUID subjectId,

        UUID staffId,

        @Size(max = 60, message = "Room cannot exceed 60 characters") String room
) {
}
