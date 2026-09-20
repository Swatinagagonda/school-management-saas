package com.schoolmanagement.exams.dto;

import java.util.List;
import java.util.UUID;

/**
 * The marks entry screen for one paper, pre-filled with whatever is already
 * recorded.
 *
 * <p>{@code editable} is computed server-side so the UI does not re-implement
 * the publish rule and drift from it. The server refuses the save regardless;
 * this only lets the screen explain itself first.
 */
public record MarksSheetResponse(
        UUID scheduleId,
        String examName,
        String className,
        String sectionName,
        String subjectName,
        String maxMarks,
        String passingMarks,
        boolean editable,
        String lockedReason,
        List<MarksSheetRow> students
) {
}
