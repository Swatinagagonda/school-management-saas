package com.schoolmanagement.people.student.dto;

import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.StudentStatus;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A student as a row in the list.
 *
 * <p>Deliberately narrower than the detail view: a list of 20 students has no
 * use for addresses or blood groups, and shipping them wastes bandwidth and
 * widens the exposure of personal data for no benefit.
 */
public record StudentSummary(
        UUID id,
        String admissionNumber,
        String firstName,
        String lastName,
        String fullName,
        Gender gender,
        LocalDate dateOfBirth,
        int age,
        StudentStatus status,
        String campusName,
        String primaryGuardianName,
        String primaryGuardianPhone,
        /** FATHER, MOTHER, ...: how the main guardian is related, so lists can say "Father: …". */
        String primaryGuardianRelationship,
        /** Current-session class and section; null when not enrolled. */
        String className,
        String sectionName,
        /** API path of the photo, or null. */
        String photoUrl,
        /** When and why they left; null while at the school (the Former students list). */
        LocalDate leftOn,
        String leavingReason
) {
}
