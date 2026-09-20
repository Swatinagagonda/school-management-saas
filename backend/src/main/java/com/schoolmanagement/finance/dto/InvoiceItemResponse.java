package com.schoolmanagement.finance.dto;

import java.util.UUID;

public record InvoiceItemResponse(
        UUID id,
        String description,
        String amount,
        String discountAmount,
        String netAmount
) {
}
