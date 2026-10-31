package com.schoolmanagement.people.staff.dto;

import java.time.Instant;

/**
 * Whether a staff member's ID card works, for the office's ID card panel.
 * Never the card's code.
 *
 * @param on                 false once the office has switched it off
 * @param switchedOffReason  why, as the office wrote it
 * @param switchedOffByName  who switched it off
 */
public record StaffCardStatus(
        boolean on,
        Instant switchedOffAt,
        String switchedOffReason,
        String switchedOffByName
) {
}
