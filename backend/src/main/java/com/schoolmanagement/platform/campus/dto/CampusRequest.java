package com.schoolmanagement.platform.campus.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CampusRequest(

        @NotBlank(message = "Campus name is required")
        @Size(max = 120) String name,

        @NotBlank(message = "Campus code is required")
        @Size(max = 20)
        @Pattern(regexp = "^[A-Z0-9_-]+$",
                message = "Code may contain uppercase letters, digits, hyphens and underscores only")
        String code,

        @Size(max = 500) String address,
        @Size(max = 100) String city,
        @Size(max = 30) String phone,
        @Email(message = "Enter a valid email address") @Size(max = 255) String email,

        /** Exactly one campus per school is primary; setting this moves it. */
        boolean primary
) {
}
