package com.schoolmanagement.people.student.dto;

import com.schoolmanagement.common.validation.PhoneNumber;
import com.schoolmanagement.people.guardian.dto.GuardianRequest;
import com.schoolmanagement.people.student.Gender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Admitting or editing a student.
 *
 * <p>Note what is absent: {@code admissionNumber} and {@code status}. The
 * admission number is generated server-side and immutable, and status changes
 * go through a dedicated endpoint so they can be audited. Leaving them out of
 * the DTO makes that structural rather than a check someone must remember --
 * a client cannot set what it cannot send.
 */
public record StudentRequest(

        @NotBlank(message = "First name is required")
        @Size(max = 80) String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 80) String lastName,

        @NotNull(message = "Date of birth is required")
        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,

        @NotNull(message = "Gender is required") Gender gender,

        @NotNull(message = "Admission date is required")
        @PastOrPresent(message = "Admission date cannot be in the future")
        LocalDate admissionDate,

        /** Optional. Defaults to the school's primary campus when absent. */
        UUID campusId,

        @Size(max = 5) String bloodGroup,
        @Size(max = 60) String nationality,
        @Size(max = 60) String religion,

        /** The school the student came from; asked on admission, printed on a TC. */
        @Size(max = 200) String previousSchool,

        @PhoneNumber
        @Size(max = 30) String phone,

        @Email(message = "Enter a valid email address")
        @Size(max = 255) String email,

        @Size(max = 500) String address,
        @Size(max = 100) String city,

        /**
         * Guardians to attach on creation.
         *
         * <p>{@code @Valid} cascades validation into each element; without it
         * the nested rules are silently skipped.
         */
        @Valid List<GuardianRequest> guardians,

        /**
         * Admission only: the section to enrol into, in the current session, in
         * the same transaction. Ignored on edit -- moving a student between
         * sections is a transfer, done from the roster.
         */
        UUID sectionId,

        @Size(max = 20, message = "Roll number cannot exceed 20 characters")
        String rollNumber
) {
}
