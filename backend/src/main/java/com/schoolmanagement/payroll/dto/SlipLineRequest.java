package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.payroll.SlipLineKind;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** A bonus or a deduction, such as "Festival bonus" or "Advance recovery". */
public record SlipLineRequest(
        @NotNull(message = "Choose bonus or deduction") SlipLineKind kind,
        @NotBlank(message = "Give the line a name")
        @Size(max = 80, message = "The name can be at most 80 characters") String label,
        @NotNull(message = "Enter an amount")
        @DecimalMin(value = "0.01", message = "The amount must be more than zero")
        @Digits(integer = 10, fraction = 2, message = "The amount may have at most 2 decimal places")
        BigDecimal amount
) {
}
