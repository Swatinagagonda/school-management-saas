package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.FeeFrequency;

import java.util.UUID;

public record FeeStructureItemResponse(
        UUID id,
        UUID feeHeadId,
        String feeHeadName,
        String feeHeadCode,
        String amount,
        FeeFrequency frequency,
        int dueDayOfMonth
) {
}
