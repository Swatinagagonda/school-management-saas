package com.schoolmanagement.exams.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Correcting a mark on a published exam. */
public final class MarkCorrectionDtos {

    private MarkCorrectionDtos() {
    }

    /**
     * @param scheduleId the paper
     * @param studentId  the student whose mark changes
     * @param marks      the new mark; an Absent or an unentered paper is completed with it
     * @param reason     why, for the record; at least 10 characters
     */
    public record Request(
            @NotNull(message = "Choose the paper") UUID scheduleId,
            @NotNull(message = "Choose the student") UUID studentId,
            @NotNull(message = "Enter the new mark")
            @DecimalMin(value = "0", message = "A mark cannot be negative")
            @Digits(integer = 4, fraction = 2, message = "At most two decimal places")
            BigDecimal marks,
            @NotBlank(message = "Give the reason for the correction")
            @Size(min = 10, max = 500, message = "The reason must be 10 to 500 characters")
            String reason) {
    }

    /**
     * One correction, as the history shows it.
     *
     * @param oldValue "Absent", "Not entered", or the mark it was
     */
    public record Entry(UUID id, UUID studentId, String studentName, UUID subjectId, String subjectName,
                        String oldValue, String newMarks, String reason, String correctedBy,
                        Instant correctedAt) {
    }

    /** What a correction returns: its record and the student's result as it now stands. */
    public record Outcome(Entry correction, StudentResultResponse result) {
    }
}
