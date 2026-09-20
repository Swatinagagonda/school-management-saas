package com.schoolmanagement.attendance.dto;

import java.util.UUID;

/**
 * A section and whether its register has been taken for a date.
 *
 * <p>The head teacher's morning question. Returned for every section rather
 * than only the unmarked ones, so the screen can show progress ("14 of 18
 * taken") instead of a list that silently shrinks.
 */
public record PendingSectionResponse(
        UUID sectionId,
        String sectionName,
        String classTeacherName,
        long enrolledStudents,
        boolean marked,
        int markedCount
) {
}
