package com.schoolmanagement.people.student.dto;

import com.schoolmanagement.people.guardian.dto.GuardianResponse;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The full student record, for the detail screen. */
public record StudentDetail(
        UUID id,
        String admissionNumber,
        String firstName,
        String lastName,
        String fullName,
        LocalDate dateOfBirth,
        int age,
        Gender gender,
        String bloodGroup,
        String nationality,
        String religion,
        String previousSchool,
        /** API path of the photo (never the storage key), or null. */
        String photoUrl,
        String phone,
        String email,
        String address,
        String city,
        LocalDate admissionDate,
        StudentStatus status,
        /** When and why they left; null while they are at the school. */
        LocalDate leftOn,
        String leavingReason,
        UUID campusId,
        String campusName,
        List<GuardianResponse> guardians,
        Instant createdAt,
        Instant updatedAt
) {
}
