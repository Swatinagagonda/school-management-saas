package com.schoolmanagement.people.enrollment.dto;

import com.schoolmanagement.people.enrollment.EnrollmentStatus;

import java.time.LocalDate;
import java.util.UUID;

/** One student's placement, as shown on their profile and in the roster. */
public record EnrollmentResponse(
        UUID id,
        UUID studentId,
        String admissionNumber,
        String studentName,
        UUID classId,
        String className,
        UUID sectionId,
        String sectionName,
        String sessionName,
        String rollNumber,
        LocalDate enrolledOn,
        EnrollmentStatus status
) {
}
