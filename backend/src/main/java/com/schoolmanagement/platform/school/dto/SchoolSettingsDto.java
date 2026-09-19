package com.schoolmanagement.platform.school.dto;

import com.schoolmanagement.platform.school.SchoolSettings;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.DayOfWeek;
import java.util.Set;

/** Per-school preferences, at the API boundary. */
public record SchoolSettingsDto(
        @NotEmpty(message = "Select at least one working day")
        Set<DayOfWeek> workingDays,

        @NotNull(message = "Week start day is required")
        DayOfWeek weekStartsOn,

        @Size(max = 20) String dateFormat,
        @Size(max = 10) String admissionNumberPrefix
) {
    public static SchoolSettingsDto from(SchoolSettings settings) {
        return new SchoolSettingsDto(settings.workingDays(), settings.weekStartsOn(),
                settings.dateFormat(), settings.admissionNumberPrefix());
    }

    public SchoolSettings toSettings() {
        return new SchoolSettings(workingDays, weekStartsOn, dateFormat, admissionNumberPrefix);
    }
}
