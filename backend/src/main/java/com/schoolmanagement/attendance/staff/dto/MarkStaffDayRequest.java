package com.schoolmanagement.attendance.staff.dto;

import com.schoolmanagement.attendance.staff.StaffAttendanceStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The staff register for one day, marked by hand. */
public record MarkStaffDayRequest(
        @NotNull(message = "Date is required") LocalDate date,
        @NotEmpty(message = "Mark at least one person")
        @Size(max = 1000) @Valid List<Entry> entries
) {

    public record Entry(
            @NotNull UUID staffId,
            @NotNull(message = "Choose a status") StaffAttendanceStatus status,
            @Size(max = 255) String remarks
    ) {
    }
}
