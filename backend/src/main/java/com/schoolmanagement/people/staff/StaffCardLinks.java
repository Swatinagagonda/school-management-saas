package com.schoolmanagement.people.staff;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The link a staff ID card's QR code holds: the verify page on this site.
 *
 * <p>The site address is {@code app.id-cards.verify-base-url}. A printed card
 * cannot be changed, so real cards are not printed until it is the school's
 * real web address.
 */
@Component
public class StaffCardLinks {

    private final String siteAddress;

    public StaffCardLinks(@Value("${app.id-cards.verify-base-url}") String siteAddress) {
        this.siteAddress = siteAddress;
    }

    /** What this person's card's QR code holds. */
    public String forCard(Staff staff) {
        return CheckinToken.verifyLink(siteAddress, staff.getCheckinToken());
    }
}
