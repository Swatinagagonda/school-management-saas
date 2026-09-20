package com.schoolmanagement.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * A whole register submitted in one request (ATT-1, ATT-3).
 *
 * <p>One request per section per day rather than one per student. Marking is a
 * single act by the teacher, so it should be a single transaction: forty
 * separate requests could half-succeed and leave a register nobody can trust.
 */
public record MarkAttendanceRequest(
        @NotNull(message = "Section is required") UUID sectionId,

        @NotNull(message = "Date is required") LocalDate date,

        @NotEmpty(message = "At least one student must be marked")
        @Size(max = 500, message = "A register cannot exceed 500 students")
        @Valid List<StudentAttendanceEntry> records,

        /**
         * Marks a holiday or non-working day anyway (ATT-5).
         *
         * <p>Honoured only when the school has enabled overrides AND the
         * caller may manage attendance settings; the service checks both.
         */
        boolean override
) {
}
