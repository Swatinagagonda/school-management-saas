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
        String address,
        Relationship relationship,
        boolean primary,
        boolean emergencyContact,
        boolean canPickup,
        /** The parent asked not to receive SMS or WhatsApp alerts. */
        boolean alertsOptOut,
        /** The day the parent agreed to WhatsApp, or null. */
        java.time.LocalDate whatsappAgreedOn
) {
}
