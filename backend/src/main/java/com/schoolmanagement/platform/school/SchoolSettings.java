package com.schoolmanagement.platform.school;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Set;

/**
 * Per-school preferences, persisted in the {@code schools.settings} JSONB column.
 *
 * <p>JSONB rather than columns because these are genuinely open-ended: each
 * phase adds a few, and a settings table with forty nullable columns is worse
 * than a document. Anything that needs to be queried, constrained or joined
 * gets a real column instead -- {@code timezone} and {@code currency} are
 * columns for exactly that reason.
 *
 * <p>A record with defaults, not a raw map, so a typo is a compile error and
 * a missing key has a defined value rather than a null.
 *
 * @param workingDays days the school operates. Read by attendance in Phase 9,
 *                    which must not let a teacher mark a Sunday.
 * @param weekStartsOn first column of any calendar or register grid
 * @param dateFormat display format hint for the frontend
 * @param admissionNumberPrefix prefix for generated admission numbers
 * @param affiliationNumber the board's affiliation number, on every printout's letterhead when set
 * @param udiseCode the school's UDISE code, on every printout's letterhead when set
 * @param printWatermark a faint logo (or name) behind every printout; on unless switched off
 */
public record SchoolSettings(
        Set<DayOfWeek> workingDays,
        DayOfWeek weekStartsOn,
        String dateFormat,
        String admissionNumberPrefix,
        String affiliationNumber,
        String udiseCode,
        Boolean printWatermark
) {

    /** The settings before the formal printouts (2026-11-06): no numbers, watermark on. */
    public SchoolSettings(Set<DayOfWeek> workingDays, DayOfWeek weekStartsOn, String dateFormat,
                          String admissionNumberPrefix) {
        this(workingDays, weekStartsOn, dateFormat, admissionNumberPrefix, null, null, null);
    }

    /** Monday to Saturday, which is the common pattern in the target market. */
    private static final Set<DayOfWeek> DEFAULT_WORKING_DAYS = Set.of(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY);

    /**
     * Applies a default for every absent value.
     *
     * <p>Runs on read as well as write, so a settings document written by an
     * earlier version of the application gains sensible values for keys that
     * did not exist then, instead of handing the rest of the code nulls.
     */
    public SchoolSettings {
        workingDays = workingDays == null || workingDays.isEmpty()
                ? DEFAULT_WORKING_DAYS
                : Set.copyOf(workingDays);
        weekStartsOn = weekStartsOn == null ? DayOfWeek.MONDAY : weekStartsOn;
        dateFormat = dateFormat == null || dateFormat.isBlank() ? "dd/MM/yyyy" : dateFormat;
        admissionNumberPrefix = admissionNumberPrefix == null || admissionNumberPrefix.isBlank()
                ? "ADM"
                : admissionNumberPrefix;
        affiliationNumber = affiliationNumber == null || affiliationNumber.isBlank() ? null : affiliationNumber.strip();
        udiseCode = udiseCode == null || udiseCode.isBlank() ? null : udiseCode.strip();
        printWatermark = printWatermark == null || printWatermark;
    }

    public static SchoolSettings defaults() {
        return new SchoolSettings(null, null, null, null, null, null, null);
    }

    public boolean isWorkingDay(DayOfWeek day) {
        return workingDays.contains(day);
    }

    /** Stable ordering for display, starting from the configured first day. */
    public List<DayOfWeek> orderedWorkingDays() {
        return java.util.Arrays.stream(DayOfWeek.values())
                .sorted(java.util.Comparator.comparingInt(
                        d -> Math.floorMod(d.getValue() - weekStartsOn.getValue(), 7)))
                .filter(workingDays::contains)
                .toList();
    }
}
