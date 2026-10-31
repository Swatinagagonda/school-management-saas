package com.schoolmanagement.people.staff.dto;

/**
 * The verify page's answer for a scanned staff card. Never the card's code.
 *
 * @param result    VALID, NOT_VALID, or UNKNOWN (not one of this school's current cards)
 * @param reason    why it is not valid; null when it is
 * @param photo     the photo as a data: URL, or null; sent with the answer so
 *                  anyone who may check a card sees the face, without needing
 *                  access to staff records
 */
public record StaffCardCheck(
        Result result,
        String reason,
        String fullName,
        String designation,
        String photo
) {

    public enum Result { VALID, NOT_VALID, UNKNOWN }
}
