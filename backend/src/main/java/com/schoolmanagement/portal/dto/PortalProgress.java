package com.schoolmanagement.portal.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * One child's progress this school year, for their family or themselves (owner, 2026-12-16, step P5): attendance, and
 * their own percentage and marks subject by subject in each published exam. Never a rank, never another student's
 * marks, never a class average beside the child.
 */
public record PortalProgress(String attendance, String minimum, boolean belowMinimum, List<Exam> exams) {

    /** One published exam: the child's own overall percentage (as on their result), and each subject. */
    public record Exam(UUID examId, String examName, LocalDate startDate, String percentage, List<Subject> subjects) {
    }

    /** One paper: the child's marks, or absent; {@code passed} null when there is no mark. */
    public record Subject(String subjectName, String marks, String maxMarks, boolean absent, Boolean passed) {
    }
}
