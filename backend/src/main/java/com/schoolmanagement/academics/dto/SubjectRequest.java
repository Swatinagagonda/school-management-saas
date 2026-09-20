package com.schoolmanagement.academics.dto;

import com.schoolmanagement.academics.subject.SubjectType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SubjectRequest(
        @NotBlank(message = "Subject name is required")
        @Size(max = 100) String name,

        @NotBlank(message = "Subject code is required")
        @Size(max = 20)
        // Lowercase is accepted and normalised to uppercase by the service.
        // Rejecting "math" outright would be a validation error the user has
        // no way to understand from a text box that looks free-form.
        @Pattern(regexp = "^[A-Za-z0-9_-]+$",
                message = "Code may contain letters, digits, hyphens and underscores only")
        String code,

        @NotNull(message = "Subject type is required") SubjectType subjectType
) {
}
