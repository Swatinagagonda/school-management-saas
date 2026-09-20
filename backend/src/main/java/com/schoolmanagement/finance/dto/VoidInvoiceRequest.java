package com.schoolmanagement.finance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cancelling an invoice. Never a delete -- the number stays used. */
public record VoidInvoiceRequest(
        @NotBlank(message = "A reason is required to void an invoice")
        @Size(max = 255) String reason
) {
}
