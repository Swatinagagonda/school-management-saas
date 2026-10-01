package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.payroll.DayBasis;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * How attendance turns into pay.
 *
 * @param latesPerDayCut every this many late arrivals in a month cost one day's pay; 0 switches it off
 */
public record PayrollSettingsRequest(
        @NotNull(message = "Choose how a day's pay is worked out") DayBasis dayBasis,
        @Min(value = 0, message = "Late arrivals per day cut cannot be negative")
        @Max(value = 31, message = "Late arrivals per day cut can be at most 31") int latesPerDayCut
) {
}
