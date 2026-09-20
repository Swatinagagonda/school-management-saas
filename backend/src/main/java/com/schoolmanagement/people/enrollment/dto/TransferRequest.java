package com.schoolmanagement.people.enrollment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Moves an existing enrolment to a different section. */
public record TransferRequest(
        @NotNull(message = "Target section is required") UUID sectionId,

        /**
         * Optional new roll number.
         *
         * <p>Roll numbers are unique per section, so the old one may well
         * collide in the new section. Omitting it clears the roll number
         * rather than carrying over a value that might be taken.
         */
        @Size(max = 20, message = "Roll number cannot exceed 20 characters")
        String rollNumber
) {
}
