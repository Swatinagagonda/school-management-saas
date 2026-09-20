package com.schoolmanagement.attendance.dto;

import java.time.DayOfWeek;
import java.util.Set;

public record AttendanceSettingsResponse(
        Set<DayOfWeek> workingDays,
        String minimumPercentage,
        boolean notifyGuardianOnAbsence,
        boolean allowHolidayOverride
) {
}
