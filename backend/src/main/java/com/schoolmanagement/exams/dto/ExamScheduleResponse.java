package com.schoolmanagement.exams.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record ExamScheduleResponse(
        UUID id,
        UUID classId,
        String className,
        UUID subjectId,
        String subjectName,
        String subjectCode,
        LocalDate examDate,
        LocalTime startTime,
        LocalTime endTime,
        String maxMarks,
        String passingMarks,
        String room,
        long marksEntered,
        long studentsMissing
) {
}
