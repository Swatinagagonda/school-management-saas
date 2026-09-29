package com.schoolmanagement.people.staff.dto;

import com.schoolmanagement.people.staff.StaffStatus;
import com.schoolmanagement.people.staff.StaffType;

import java.util.UUID;

/**
 * A staff member as a row in the list.
 *
 * <p>Deliberately excludes salary. A list is visible to anyone with
 * {@code staff:read}, which includes accountants and administrators, but
 * broadcasting every colleague's pay on a browsable screen is a mistake that
 * is hard to walk back. It appears on the detail view, behind its own check.
 */
public record StaffSummary(
        UUID id,
        String employeeNumber,
        String firstName,
        String lastName,
        String fullName,
        String designation,
        String department,
        StaffType staffType,
        StaffStatus status,
        String phone,
        String email,
        String campusName,
        boolean hasLogin,
        /** API path of the photo; absent when there is none. */
        String photoUrl
) {
}
