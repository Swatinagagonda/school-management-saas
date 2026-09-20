package com.schoolmanagement.academics.dto;

import java.util.UUID;

public record ClassSubjectResponse(
        UUID subjectId,
        String subjectName,
        String subjectCode,
        int maxMarks,
        int passingMarks,
        boolean elective,
        UUID teacherId,
        String teacherName
) {
}
