package com.schoolmanagement.timetable.dto;

import java.time.LocalTime;
import java.util.UUID;

/**
 * One scheduled lesson.
 *
 * <p>Carries the section as well as the subject and teacher, because the
 * teacher grid (TTB-4) shows the same record from the other direction and must
 * say which class the teacher is with.
 */
public record TimetableEntryResponse(
        UUID id,
        UUID sectionId,
        String sectionName,
        short dayOfWeek,
        UUID periodSlotId,
        String periodName,
        LocalTime startTime,
        LocalTime endTime,
        UUID subjectId,
        String subjectName,
        String subjectCode,
        UUID staffId,
        String staffName,
        String room
) {
}
