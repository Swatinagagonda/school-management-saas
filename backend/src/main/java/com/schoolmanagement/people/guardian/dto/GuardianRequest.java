package com.schoolmanagement.people.guardian.dto;

import com.schoolmanagement.people.guardian.Relationship;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * A guardian to attach to a student.
 *
 * <p>To link a parent already on file -- a sibling's -- send their id in
 * {@code existingGuardianId}; the record on file is used and the name and
 * phone here are ignored. Without it a new guardian is created. The screen
 * finds candidates with the guardian-matches lookup and the clerk confirms
 * the match: two people can share a phone, so it is not guessed.
 */
public record GuardianRequest(

        @NotBlank(message = "First name is required")
        @Size(max = 80) String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 80) String lastName,

        /**
         * Loose on purpose. International numbers vary enormously and a strict
         * pattern rejects legitimate ones; the useful checks are "present" and
         * "plausible length".
         */
        @NotBlank(message = "Phone number is required")
        @Pattern(regexp = "^[+0-9][0-9 ()+-]{6,29}$",
                message = "Enter a valid phone number")
        String phone,

        @Size(max = 30) String alternatePhone,

        @Email(message = "Enter a valid email address")
        @Size(max = 255) String email,

        @Size(max = 100) String occupation,
        @Size(max = 40) String nationalId,
        @Size(max = 500) String address,

        @NotNull(message = "Relationship is required") Relationship relationship,

        boolean primary,
        boolean emergencyContact,
        boolean canPickup,

        UUID existingGuardianId
) {
}
