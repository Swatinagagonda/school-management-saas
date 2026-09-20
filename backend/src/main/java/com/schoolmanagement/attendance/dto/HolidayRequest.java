package com.schoolmanagement.attendance.dto;

import com.schoolmanagement.attendance.HolidayType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record HolidayRequest(
        @NotNull(message = "Date is required") LocalDate date,

        @NotBlank(message = "Name is required")
        @Size(max = 150) String name,

        @NotNull(message = "Type is required") HolidayType holidayType,

        /** Null means the whole school is closed. */
        UUID campusId
) {
}
