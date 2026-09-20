package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ExpenseRequest(
        @NotBlank(message = "Category is required")
        @Size(max = 60) String category,

        @NotBlank(message = "Description is required")
        @Size(max = 255) String description,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "An expense must be greater than zero")
        BigDecimal amount,

        @NotNull(message = "Date is required")
        @PastOrPresent(message = "An expense cannot be dated in the future")
        LocalDate expenseDate,

        @NotNull(message = "Payment method is required") PaymentMethod paymentMethod,

        @Size(max = 150) String vendor,

        @Size(max = 80) String referenceNumber,

        UUID campusId
) {
}
