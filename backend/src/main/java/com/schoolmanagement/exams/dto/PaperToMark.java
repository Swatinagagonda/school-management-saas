package com.schoolmanagement.exams.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * One paper a teacher marks, for one of their sections: their own work list on the marks page and the
 * dashboard. {@code entered} counts students with a mark or marked absent, out of those enrolled.
 */
public record PaperToMark(
        UUID examId,
        String examName,
        UUID scheduleId,
        String subjectName,
        String className,
        UUID sectionId,
        String sectionName,
        LocalDate examDate,
        int entered,
        int total
) {
}
