package com.schoolmanagement.finance.dto;

/**
 * The school's name and contact lines, for the top of a printed receipt or
 * voucher. Carried with the print data so a clerk without access to the
 * school's settings can still print.
 *
 * @param hasLogo whether {@code GET /settings/school/logo} has an image
 * @param affiliationNumber the board's affiliation number, or null
 * @param udiseCode the UDISE code, or null
 * @param watermark a faint logo (or the name) behind the printout (owner, 2026-11-06)
 */
public record Letterhead(
        String name,
        String address,
        String city,
        String phone,
        String email,
        boolean hasLogo,
        String currency,
        String affiliationNumber,
        String udiseCode,
        boolean watermark
) {
}
