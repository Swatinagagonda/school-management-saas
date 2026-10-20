package com.schoolmanagement.people.enquiry.dto;

import com.schoolmanagement.people.enquiry.EnquirySource;
import com.schoolmanagement.people.enquiry.EnquiryStatus;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.student.Gender;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * An enquiry as the office sees it.
 *
 * @param studentId              the student it became, once admitted
 * @param studentAdmissionNumber that student's admission number
 */
public record EnquiryResponse(
        UUID id,
        String enquiryNumber,
        EnquiryStatus status,
        EnquirySource source,
        String childFirstName,
        String childLastName,
        LocalDate dateOfBirth,
        Gender gender,
        UUID classId,
        String className,
        String parentFirstName,
        String parentLastName,
        Relationship relationship,
        String phone,
        String email,
        String notes,
        LocalDate visitOn,
        LocalTime visitTime,
        String closedReason,
        UUID studentId,
        String studentAdmissionNumber,
        Instant createdAt,
        Instant statusChangedAt
) {
}
