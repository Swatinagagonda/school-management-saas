package com.schoolmanagement.platform.campus;

import java.util.UUID;

/** A campus, as the API exposes it. Never the entity, and never school_id. */
public record CampusResponse(
        UUID id,
        String name,
        String code,
        String address,
        String city,
        String phone,
        String email,
        boolean primary,
        boolean active
) {
    public static CampusResponse from(Campus campus) {
        return new CampusResponse(
                campus.getUuid(), campus.getName(), campus.getCode(),
                campus.getAddress(), campus.getCity(), campus.getPhone(),
                campus.getEmail(), campus.isPrimary(), campus.isActive());
    }
}
