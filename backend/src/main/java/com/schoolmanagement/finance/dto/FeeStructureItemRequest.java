package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.FeeFrequency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record FeeStructureItemRequest(
        @NotNull(message = "Fee head is required") UUID feeHeadId,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.00", message = "Amount cannot be negative")
        BigDecimal amount,

        @NotNull(message = "Frequency is required") FeeFrequency frequency,

        /** Capped at 28 so a due date always exists, even in February. */
        @Min(value = 1, message = "Due day must be between 1 and 28")
        @Max(value = 28, message = "Due day must be between 1 and 28")
        int dueDayOfMonth
) {
}
