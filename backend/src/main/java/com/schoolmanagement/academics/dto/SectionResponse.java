package com.schoolmanagement.academics.dto;

import java.util.UUID;

/**
 * A section, with live occupancy.
 *
 * @param occupied  seats taken in the current session
 * @param capacity  null means no limit
 */
public record SectionResponse(
        UUID id,
        String name,
        String displayName,
        Integer capacity,
        long occupied,
        UUID classTeacherId,
        String classTeacherName
) {
}
