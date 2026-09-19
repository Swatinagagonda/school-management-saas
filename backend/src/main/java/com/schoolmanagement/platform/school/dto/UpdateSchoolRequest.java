package com.schoolmanagement.platform.school.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Editable parts of a school profile.
 *
 * <p>Note what is absent: {@code code}, {@code subdomain}, {@code status} and
 * {@code plan}. A school cannot change its own subscription status by PUTting
 * a field, and the code is immutable because document numbers already issued
 * contain it. Leaving them out of the DTO makes that structural rather than a
 * check someone has to remember.
 */
public record UpdateSchoolRequest(

        @NotBlank(message = "School name is required")
        @Size(max = 150) String name,

        @Email(message = "Enter a valid email address")
        @Size(max = 255) String email,

        @Size(max = 30) String phone,
        @Size(max = 500) String address,
        @Size(max = 100) String city,
        @Size(max = 100) String country,
        @Size(max = 500) String logoUrl,

        @NotBlank(message = "Timezone is required")
        @Size(max = 50) String timezone,

        @NotBlank(message = "Currency is required")
        @Pattern(regexp = "^[A-Z]{3}$", message = "Currency must be a 3-letter ISO code")
        String currency,

        @NotBlank(message = "Locale is required")
        @Size(max = 10) String locale,

        @Valid SchoolSettingsDto settings
) {
}
