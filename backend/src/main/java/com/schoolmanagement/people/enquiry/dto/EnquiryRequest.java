package com.schoolmanagement.people.enquiry.dto;

import com.schoolmanagement.common.validation.PhoneNumber;
import com.schoolmanagement.people.enquiry.EnquirySource;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.student.Gender;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Recording or correcting an enquiry.
 *
 * <p>No status here: that moves through its own endpoint, and ADMITTED only by
 * admitting the child. The child's date of birth and gender are optional
 * because a first phone call often does not give them; the admission form
 * asks for them when the time comes.
 */
public record EnquiryRequest(

        @NotBlank(message = "The child's first name is required")
        @Size(max = 80) String childFirstName,

        @NotBlank(message = "The child's last name is required")
        @Size(max = 80) String childLastName,

        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,

        Gender gender,

        /** The class the family wants; optional. */
        UUID classId,

        @NotBlank(message = "The parent's first name is required")
        @Size(max = 80) String parentFirstName,

        @NotBlank(message = "The parent's last name is required")
        @Size(max = 80) String parentLastName,

        @NotNull(message = "Relationship is required") Relationship relationship,

        @NotBlank(message = "A phone number is required")
        @PhoneNumber
        @Size(max = 30) String phone,

        @Email(message = "Enter a valid email address")
        @Size(max = 255) String email,

        @NotNull(message = "Source is required") EnquirySource source,

        @Size(max = 2000, message = "Notes cannot exceed 2000 characters") String notes
) {
}
