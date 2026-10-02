package com.schoolmanagement.attendance.staff;

/**
 * What a scan presented: the address it arrived from, the position and
 * accuracy the phone reported, how far that is from school, and which check
 * let it through. Kept with the day so an odd pattern can be seen afterwards
 * -- the location check trusts the phone, and a phone can be made to lie.
 *
 * @param address  as the server saw it; behind a trusted proxy, the client's own
 * @param latitude null when the phone gave no position
 */
public record ScanOrigin(
        String address,
        Double latitude,
        Double longitude,
        Double accuracyMeters,
        Integer distanceMeters,
        SiteCheck.Via via
) {
}
