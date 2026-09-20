package com.schoolmanagement.exams.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * One student's mark in a submitted grid.
 *
 * <p>{@code absent} and {@code marksObtained} are mutually exclusive, and the
 * service rejects a row carrying both. Absent is not zero: a zero means the
 * student sat the paper and scored nothing, which is a different fact.
 */
public record MarkEntry(
        UUID studentId,

        @DecimalMin(value = "0.00", message = "Marks cannot be negative")
        BigDecimal marksObtained,

        boolean absent,

        @Size(max = 255) String remarks
) {
}
