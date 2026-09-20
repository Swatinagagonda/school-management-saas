package com.schoolmanagement.finance.dto;

import java.util.UUID;

public record PaymentAllocationResponse(
        UUID invoiceId,
        String invoiceNumber,
        String allocatedAmount,
        String invoiceBalanceAfter
) {
}
