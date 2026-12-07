package com.schoolmanagement.finance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * What a class pays in the current session (FEE-2).
 *
 * <p>No session id: a structure is always created against the school's current
 * session, for the same reason enrolment is. Letting a client name the session
 * would put re-pricing a closed year one request away.
 */
public record FeeStructureRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 120) String name,

        @NotNull(message = "Class is required") UUID classId,

        /** Null means the structure applies to every campus. */
        UUID campusId,

        @NotEmpty(message = "A structure needs at least one fee head")
        @Size(max = 50, message = "A structure cannot exceed 50 items")
        @Valid List<FeeStructureItemRequest> items,

        /**
         * The amounts are for the whole year, billed by each student's plan (owner, 2026-12-07). Null or false:
         * per charge, as every list was before.
         */
        Boolean amountsYearly
) {

    /** A per-charge list, as before payment plans. */
    public FeeStructureRequest(String name, UUID classId, UUID campusId, List<FeeStructureItemRequest> items) {
        this(name, classId, campusId, items, null);
    }
}
