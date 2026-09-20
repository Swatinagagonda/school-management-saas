package com.schoolmanagement.exams.dto;

import java.util.UUID;

/**
 * One row of the marks entry grid.
 *
 * <p>{@code marksObtained} and {@code absent} are both empty when nothing has
 * been entered yet, which is how the UI distinguishes "not marked" from
 * "scored zero".
 */
public record MarksSheetRow(
        UUID studentId,
        String admissionNumber,
        String studentName,
        String rollNumber,
        String marksObtained,
        boolean absent,
        String remarks,
        Boolean passed
) {
}
