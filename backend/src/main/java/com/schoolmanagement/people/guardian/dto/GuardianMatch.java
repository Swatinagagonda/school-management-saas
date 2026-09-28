package com.schoolmanagement.people.guardian.dto;

import java.util.List;
import java.util.UUID;

/**
 * A parent already on file who may be the one being entered.
 *
 * <p>Carries just enough for the clerk to recognise them -- name, phone, and
 * the children they already have here -- and nothing else.
 *
 * @param matchedOn {@code PHONE}, {@code NATIONAL_ID} or both, so the screen
 *                  can say why this person was suggested
 */
public record GuardianMatch(
        UUID id,
        String firstName,
        String lastName,
        String fullName,
        String phone,
        String nationalId,
        List<String> matchedOn,
        List<Child> children
) {
    public record Child(UUID id, String fullName, String admissionNumber) {
    }
}
