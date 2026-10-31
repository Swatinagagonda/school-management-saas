package com.schoolmanagement.people.staff.dto;

import java.util.UUID;

/**
 * What a staff ID card shows.
 *
 * <p>The QR payload is a credential: whoever holds the card checks in as this
 * person. It is returned only to those who may edit staff ({@code staff:update}),
 * never in the ordinary staff list or profile.
 *
 * @param photoUrl  API path of the photo; null when there is none
 * @param qrPayload what the card's QR code holds: the link to the verify page
 */
public record CheckinCard(
        UUID staffId,
        String employeeNumber,
        String fullName,
        String designation,
        String department,
        String photoUrl,
        String qrPayload
) {
}
