package com.schoolmanagement.exams.dto;

import java.util.UUID;

/** One subject's line on a student's result. */
public record SubjectResultResponse(
        UUID subjectId,
        String subjectName,
        String subjectCode,
        String maxMarks,
        String passingMarks,
        String marksObtained,
        boolean absent,
        Boolean passed,
        String percentage,
        String grade,
        /** The teacher's remark on this paper, if any. */
        String remarks
) {
}
