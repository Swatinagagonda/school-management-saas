package com.schoolmanagement.exams.dto;

import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** The class teacher's remarks for one section in one exam. */
public final class RemarkDtos {

    private RemarkDtos() {
    }

    /**
     * @param canEdit      whether the caller may write these remarks (the class teacher, or an exam manager)
     * @param classTeacher the section's class teacher, for the heading
     */
    public record RemarksSheet(boolean canEdit, String classTeacher, List<RemarkRow> rows) {
    }

    public record RemarkRow(UUID studentId, String studentName, String rollNumber, String remark, String writtenBy) {
    }

    public record SaveRemarkRequest(@Size(max = 600) String remark) {
    }
}
