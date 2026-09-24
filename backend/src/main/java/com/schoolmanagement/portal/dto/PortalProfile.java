package com.schoolmanagement.portal.dto;

import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentStatus;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A student, as their family or they themselves see them.
 *
 * <p>Minimised on purpose. No national id, no address, no phone or email, no
 * medical notes, and above all <strong>no other guardian</strong>: a
 * separated parent must not learn the other parent's number or address
 * through their child's page. What is here is what a report card shows.
 *
 * @param relationship the caller's relationship to the child; null when a
 *                     student is looking at themselves
 */
public record PortalProfile(
        UUID id,
        String admissionNumber,
        String firstName,
        String lastName,
        String fullName,
        LocalDate dateOfBirth,
        Gender gender,
        StudentStatus status,
        String photoUrl,
        String sessionName,
        String className,
        String sectionName,
        String rollNumber,
        Relationship relationship
) {
}
