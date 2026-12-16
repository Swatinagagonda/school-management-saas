package com.schoolmanagement.people.staff.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.people.student.Gender;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The full staff record.
 *
 * <p>Money is serialised as a JSON string, not a number: a JSON number is a
 * double in most parsers, and a salary that loses precision in transit is
 * exactly the class of bug this project avoids everywhere else.
 */
public record StaffDetail(
        UUID id,
        String employeeNumber,
        String firstName,
        String lastName,
        String fullName,
        Gender gender,
        LocalDate dateOfBirth,
        Integer age,
        String phone,
        String email,
        String address,
        String city,
        String photoUrl,
        String designation,
        String department,
        String bloodGroup,
        StaffType staffType,
        LocalDate joiningDate,
        int yearsOfService,
        String qualification,
        Integer experienceYears,

        /**
         * Serialised as a JSON STRING, not a number.
         *
         * <p>A JSON number is a double in most parsers, so 82500.50 arrives as
         * 82500.5 and precision is lost on the way to a payslip. The shape
         * annotation also preserves the trailing zero, which matters when the
         * value is rendered straight onto a document.
         */
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        BigDecimal basicSalary,
        StaffStatus status,
        /** The last working day of someone who has left (V85); null while they work here. */
        LocalDate leftOn,
        UUID campusId,
        String campusName,
        boolean hasLogin,
        String loginEmail,
        List<String> roles,
        Instant createdAt,
        Instant updatedAt
) {
}
