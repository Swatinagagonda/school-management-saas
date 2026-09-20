package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.PaymentMethod;

import java.time.LocalDate;
import java.util.UUID;

public record ExpenseResponse(
        UUID id,
        String category,
        String description,
        String amount,
        LocalDate expenseDate,
        PaymentMethod paymentMethod,
        String vendor,
        String referenceNumber,
        UUID campusId,
        String campusName
) {
}
