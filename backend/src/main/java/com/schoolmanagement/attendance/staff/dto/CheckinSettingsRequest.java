package com.schoolmanagement.attendance.staff.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * When "late" starts, and where scans must come from.
 *
 * @param allowedNetworks the school's internet addresses, comma-separated
 * @param newCardsOnly    refuse the old printed check-in cards; left out, it stays as it is
 */
public record CheckinSettingsRequest(
        @NotNull(message = "Choose when late starts") LocalTime lateAfter,
        boolean requireLocation,
        @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
        @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
        @Min(value = 20, message = "The distance must be at least 20 m")
        @Max(value = 5000, message = "The distance must be at most 5,000 m")
        int radiusMeters,
        boolean requireNetwork,
        @Size(max = 500) String allowedNetworks,
        Boolean newCardsOnly
) {

    /** The request before the new ID cards: old cards stay as they are. */
    public CheckinSettingsRequest(LocalTime lateAfter, boolean requireLocation, BigDecimal latitude,
                                  BigDecimal longitude, int radiusMeters, boolean requireNetwork,
                                  String allowedNetworks) {
        this(lateAfter, requireLocation, latitude, longitude, radiusMeters, requireNetwork, allowedNetworks, null);
    }
}
