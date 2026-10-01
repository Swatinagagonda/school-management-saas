package com.schoolmanagement.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Rejecting a loan, or withdrawing the request. The reason stays on it. */
public record LoanDecisionRequest(
        @NotBlank(message = "Give a reason")
        @Size(max = 255, message = "The reason can be at most 255 characters") String reason
) {
}
