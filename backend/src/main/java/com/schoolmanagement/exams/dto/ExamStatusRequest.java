package com.schoolmanagement.exams.dto;

import com.schoolmanagement.exams.ExamStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Moves an exam between working states.
 *
 * <p>Publication is deliberately NOT done through here. It is a separate
 * endpoint with its own permission, because releasing results to families is a
 * different act from marking an exam as ongoing.
 */
public record ExamStatusRequest(
        @NotNull(message = "Status is required") ExamStatus status
) {
}
