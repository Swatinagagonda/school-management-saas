package com.schoolmanagement.attendance.staff.dto;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * @param yourAddress the address this request arrived from, so an administrator
 *                    standing at school can add it with one tap
 */
public record CheckinSettingsResponse(
        LocalTime lateAfter,
        boolean requireLocation,
        BigDecimal latitude,
        BigDecimal longitude,
        int radiusMeters,
        boolean requireNetwork,
        String allowedNetworks,
        String yourAddress,
        boolean newCardsOnly
) {
}
