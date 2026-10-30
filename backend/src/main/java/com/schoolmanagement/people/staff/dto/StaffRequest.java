package com.schoolmanagement.people.staff.dto;

import com.schoolmanagement.common.validation.PhoneNumber;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.student.Gender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Hiring or editing a staff member.
 *
 * <p>Note what is absent: {@code employeeNumber} and {@code status}. The
 * number is generated server-side and immutable; status changes go through a
 * dedicated endpoint so they can be audited and can deactivate a login. A
 * client cannot set what it cannot send.
 */
public record StaffRequest(

        @NotBlank(message = "First name is required")
        @Size(max = 80) String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 80) String lastName,

        @NotNull(message = "Gender is required") Gender gender,

        @NotBlank(message = "Phone number is required")
        @PhoneNumber
        @Size(max = 30)
        String phone,

        @NotBlank(message = "Designation is required")
        @Size(max = 100) String designation,

        @NotNull(message = "Staff type is required") StaffType staffType,

        @NotNull(message = "Joining date is required")
        @PastOrPresent(message = "Joining date cannot be in the future")
        LocalDate joiningDate,

        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,

        UUID campusId,

        @Email(message = "Enter a valid email address")
        @Size(max = 255) String email,

        @Size(max = 500) String address,
        @Size(max = 100) String city,
        @Size(max = 100) String department,
        @Size(max = 200) String qualification,

        @Min(value = 0, message = "Experience cannot be negative")
        Integer experienceYears,

        /**
         * {@code BigDecimal}, never a double, and constrained to two decimal
         * places to match the NUMERIC(12,2) column.
         */
        @DecimalMin(value = "0.0", message = "Salary cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Salary may have at most 2 decimal places")
        BigDecimal basicSalary,

        /** Optional. When present, a login account is created atomically. */
        @Valid CreateLoginRequest login,

        /** Optional; for the staff ID card (V41). */
        @Size(max = 5) String bloodGroup
) {

    /** The request as it was before blood group (V41): none given. */
    public StaffRequest(String firstName, String lastName, Gender gender, String phone, String designation,
                        StaffType staffType, LocalDate joiningDate, LocalDate dateOfBirth, UUID campusId,
                        String email, String address, String city, String department, String qualification,
                        Integer experienceYears, BigDecimal basicSalary, CreateLoginRequest login) {
        this(firstName, lastName, gender, phone, designation, staffType, joiningDate, dateOfBirth, campusId,
                email, address, city, department, qualification, experienceYears, basicSalary, login, null);
    }
}
