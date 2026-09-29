package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.ConcessionType;

import java.time.LocalDate;
import java.util.UUID;

public record ConcessionResponse(
        UUID id,
        UUID studentId,
        String studentName,
        UUID feeHeadId,
        /** Null means it applies to every head. */
        String feeHeadName,
        ConcessionType concessionType,
        String value,
        String reason,
        LocalDate validFrom,
        LocalDate validTo,
        boolean exemptLateFee
) {
}
