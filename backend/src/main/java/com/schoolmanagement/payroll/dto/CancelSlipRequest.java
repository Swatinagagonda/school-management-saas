package com.schoolmanagement.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Withdrawing an issued slip. The reason stays on it. */
public record CancelSlipRequest(
        @NotBlank(message = "A reason is required to cancel a salary slip")
        @Size(max = 255) String reason
) {
}
