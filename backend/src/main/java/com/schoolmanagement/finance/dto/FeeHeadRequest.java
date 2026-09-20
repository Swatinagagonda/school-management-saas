package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.FeeHeadType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record FeeHeadRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 100) String name,

        @NotBlank(message = "Code is required")
        @Size(max = 20)
        @Pattern(regexp = "^[A-Za-z0-9_-]+$",
                message = "Code may contain letters, digits, hyphens and underscores only")
        String code,

        @NotNull(message = "Type is required") FeeHeadType headType,

        @DecimalMin(value = "0.00", message = "Default amount cannot be negative")
        BigDecimal defaultAmount,

        boolean refundable,

        int displayOrder
) {
}
