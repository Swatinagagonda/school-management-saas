package com.schoolmanagement.academics.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SectionRequest(
        @NotBlank(message = "Section name is required")
        @Size(max = 30) String name,

        /** Null means no limit. Zero would silently reject every student. */
        @Min(value = 1, message = "Capacity must be at least 1")
        Integer capacity,

        /** Must be active teaching staff; the service enforces that. */
        UUID classTeacherId
) {
}
