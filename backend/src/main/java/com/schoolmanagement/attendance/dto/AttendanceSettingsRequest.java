package com.schoolmanagement.attendance.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.util.Set;

public record AttendanceSettingsRequest(
        /** ISO weekdays the school operates. At least one, at most seven. */
        @NotEmpty(message = "At least one working day is required")
        @Size(max = 7, message = "There are only seven days in a week")
        Set<DayOfWeek> workingDays,

        @NotNull(message = "Minimum percentage is required")
        @DecimalMin(value = "0.00", message = "Minimum percentage cannot be negative")
        @DecimalMax(value = "100.00", message = "Minimum percentage cannot exceed 100")
        BigDecimal minimumPercentage,

        boolean notifyGuardianOnAbsence,

        boolean allowHolidayOverride
) {
}
