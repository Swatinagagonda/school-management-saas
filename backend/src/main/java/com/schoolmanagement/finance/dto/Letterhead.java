package com.schoolmanagement.finance.dto;

/**
 * The school's name and contact lines, for the top of a printed receipt or
 * voucher. Carried with the print data so a clerk without access to the
 * school's settings can still print.
 *
 * @param hasLogo whether {@code GET /settings/school/logo} has an image
 */
public record Letterhead(
        String name,
        String address,
        String city,
        String phone,
        String email,
        boolean hasLogo,
        String currency
) {
}
