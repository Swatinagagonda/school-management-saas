package com.schoolmanagement.attendance.staff.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * One scanned ID card.
 *
 * @param code           exactly what the camera read from the QR code
 * @param latitude       the phone's position, when the school checks location
 * @param accuracyMeters how unsure the phone is of that position
 */
public record ScanRequest(
        @NotBlank(message = "Nothing was scanned") @Size(max = 200) String code,
        @DecimalMin("-90") @DecimalMax("90") Double latitude,
        @DecimalMin("-180") @DecimalMax("180") Double longitude,
        @DecimalMin("0") Double accuracyMeters
) {
}
