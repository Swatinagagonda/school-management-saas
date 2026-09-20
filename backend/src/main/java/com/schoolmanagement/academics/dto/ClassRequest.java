package com.schoolmanagement.academics.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ClassRequest(
        @NotBlank(message = "Class name is required")
        @Size(max = 60) String name,

        /**
         * Ordinal position. Negative values allowed for pre-primary years, so
         * Nursery can sit before Grade 1 without special-casing the sort.
         */
        @Min(value = -5, message = "Level must be between -5 and 20")
        @Max(value = 20, message = "Level must be between -5 and 20")
        int numericLevel,

        UUID campusId
) {
}
