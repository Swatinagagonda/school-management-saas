package com.schoolmanagement.people.guardian.dto;

import com.schoolmanagement.people.guardian.Relationship;

import java.util.UUID;

/** A guardian as attached to one student. */
public record GuardianResponse(
        UUID id,
        String firstName,
        String lastName,
        String fullName,
        String phone,
        String alternatePhone,
        String email,
        String occupation,
        String nationalId,
        String address,
        Relationship relationship,
        boolean primary,
        boolean emergencyContact,
        boolean canPickup
) {
}
