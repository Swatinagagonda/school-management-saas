package com.schoolmanagement.platform.school;

import java.time.Instant;
import java.util.List;

/**
 * A school's own ID card design, as saved (V40). Plain values, checked by
 * the ID card design policy when saved; this record only carries them.
 *
 * @param brandColour   "#RRGGBB", the band and the strip
 * @param logoPosition  HEADER_RIGHT or HEADER_LEFT
 * @param fields        the details under a child's name, in order
 * @param staffFields   the details on staff cards, in order; empty in a
 *                      design saved before staff cards, meaning all of them
 * @param changedById   who last saved it (a user's id), for "Last changed by"
 * @param changedByName their name as it was then
 * @param changedAt     when
 */
public record IdCardDesign(
        String brandColour,
        String logoPosition,
        List<String> fields,
        List<String> staffFields,
        Long changedById,
        String changedByName,
        Instant changedAt
) {

    public IdCardDesign {
        fields = fields == null ? List.of() : List.copyOf(fields);
        staffFields = staffFields == null ? List.of() : List.copyOf(staffFields);
    }
}
