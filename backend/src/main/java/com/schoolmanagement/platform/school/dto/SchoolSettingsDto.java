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
        @Size(max = 10) String admissionNumberPrefix,
        /** The board's affiliation number, printed on the letterhead when set (owner, 2026-11-06). */
        @Size(max = 40, message = "Keep the affiliation number under 40 characters") String affiliationNumber,
        /** The UDISE code: 11 digits. */
        @jakarta.validation.constraints.Pattern(regexp = "^$|^\\d{11}$", message = "A UDISE code is 11 digits")
        String udiseCode,
        /** A faint logo (or the school's name) behind every printout. On when not given. */
        Boolean printWatermark
) {
    /** As before the formal printouts: no numbers, watermark on. */
    public SchoolSettingsDto(Set<DayOfWeek> workingDays, DayOfWeek weekStartsOn, String dateFormat,
                             String admissionNumberPrefix) {
        this(workingDays, weekStartsOn, dateFormat, admissionNumberPrefix, null, null, null);
    }

    public static SchoolSettingsDto from(SchoolSettings settings) {
        return new SchoolSettingsDto(settings.workingDays(), settings.weekStartsOn(),
                settings.dateFormat(), settings.admissionNumberPrefix(), settings.affiliationNumber(),
                settings.udiseCode(), settings.printWatermark());
    }

    public SchoolSettings toSettings() {
        return new SchoolSettings(workingDays, weekStartsOn, dateFormat, admissionNumberPrefix, affiliationNumber,
                udiseCode, printWatermark);
    }
}
