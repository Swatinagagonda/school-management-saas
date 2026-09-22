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
        /**
         * The class this section belongs to.
         *
         * <p>A section is never meaningful without it -- {@code displayName}
         * already embeds the class name -- and screens that work from a
         * section, such as the timetable editor, need the id to load that
         * class's curriculum.
         */
        UUID classId,
        String className,
        Integer capacity,
        long occupied,
        UUID classTeacherId,
        String classTeacherName
) {
}
