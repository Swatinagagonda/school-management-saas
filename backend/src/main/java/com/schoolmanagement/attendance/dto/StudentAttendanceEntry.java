package com.schoolmanagement.attendance.dto;

import com.schoolmanagement.attendance.AttendanceStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** One student's status within a submitted register. */
public record StudentAttendanceEntry(
        @NotNull(message = "Student is required") UUID studentId,

        @NotNull(message = "Status is required") AttendanceStatus status,

        @Size(max = 255, message = "Remarks cannot exceed 255 characters")
        String remarks
) {
}
