package com.schoolmanagement.leave.dto;

import com.schoolmanagement.leave.LeaveType;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** The dates being filled in, for counting the working days before asking. */
public record LeavePreviewRequest(
        LeaveType leaveType,
        @NotNull LocalDate fromDate,
        @NotNull LocalDate toDate,
        boolean halfDay) {
}
