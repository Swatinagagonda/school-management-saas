package com.schoolmanagement.academics.dto;

import java.util.UUID;

/**
 * How far the school's class set-up has got this school year, for the guide at the top of the Classes page.
 * Counts only; each {@code first...} names where that step's "Next step" goes, or is null when nothing is
 * missing there.
 */
public record ClassSetupStatus(
        int classes,
        int classesWithoutSections,
        int sectionsWithoutClassTeacher,
        UUID firstClassMissingSections,
        int classesWithoutSubjects,
        int classesWithSubjectsUntaught,
        UUID firstClassMissingTeachers,
        long studentsNotInAClass,
        UUID firstSection
) {
}
