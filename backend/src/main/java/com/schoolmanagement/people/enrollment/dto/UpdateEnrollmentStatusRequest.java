package com.schoolmanagement.people.enrollment.dto;

import com.schoolmanagement.people.enrollment.EnrollmentStatus;
import jakarta.validation.constraints.NotNull;

/** Closes out an enrolment: withdrawal, completion or transfer out. */
public record UpdateEnrollmentStatusRequest(
        @NotNull(message = "Status is required") EnrollmentStatus status
) {
}
