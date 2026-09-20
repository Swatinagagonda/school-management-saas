package com.schoolmanagement.finance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Undoing a payment (FEE-12).
 *
 * <p>Produces a compensating entry, never a delete. A vanished receipt is an
 * unanswerable question when the parent is holding the printed copy.
 */
public record ReversePaymentRequest(
        @NotBlank(message = "A reason is required to reverse a payment")
        @Size(max = 500) String reason
) {
}
