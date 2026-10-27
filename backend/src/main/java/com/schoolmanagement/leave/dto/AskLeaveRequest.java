package com.schoolmanagement.leave.dto;

import com.schoolmanagement.leave.LeaveType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Asking for your own leave. A half day is for a single date. */
public record AskLeaveRequest(
        @NotNull(message = "Choose the type of leave") LeaveType leaveType,
        @NotNull(message = "Choose the first day") LocalDate fromDate,
        @NotNull(message = "Choose the last day") LocalDate toDate,
        boolean halfDay,
        @NotBlank(message = "Give a reason") @Size(max = 500, message = "Keep the reason under 500 characters") String reason) {
}
