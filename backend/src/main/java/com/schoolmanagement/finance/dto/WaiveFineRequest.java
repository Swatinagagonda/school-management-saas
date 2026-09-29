package com.schoolmanagement.finance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Clearing one invoice's late fee. The reason is kept with the invoice. */
public record WaiveFineRequest(
        @NotBlank(message = "A reason is required to waive a late fee")
        @Size(max = 255) String reason
) {
}
