package com.schoolmanagement.people.assignment.dto;

import java.util.UUID;

public record TeacherAssignmentResponse(
        UUID id,
        UUID staffId,
        String teacherName,
        String employeeNumber,
        UUID sectionId,
        String sectionName,
        UUID subjectId,
        String subjectName,
        String subjectCode,
        String sessionName
) {
}
