package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.ConcessionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A discount for one student (FEE-3).
 *
 * <p>The reason is required, not optional. An unexplained discount on a fee
 * ledger is how fee fraud happens; demanding one makes the ledger auditable.
 */
public record ConcessionRequest(
        @NotNull(message = "Student is required") UUID studentId,

        /** Null applies the concession to every fee head. */
        UUID feeHeadId,

        @NotNull(message = "Type is required") ConcessionType concessionType,

        @NotNull(message = "Value is required")
        @DecimalMin(value = "0.00", message = "Value cannot be negative")
        BigDecimal value,

        @NotBlank(message = "A reason is required for every concession")
        @Size(max = 255) String reason,

        @NotNull(message = "Start date is required") LocalDate validFrom,

        LocalDate validTo,

        /** While active, the late-fee rule skips this student. Null means no. */
        Boolean exemptLateFee
) {
}
