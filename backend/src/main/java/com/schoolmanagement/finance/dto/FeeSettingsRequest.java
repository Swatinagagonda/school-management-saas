package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.LateFeeMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * The late-fee rule and the bank details a fee voucher prints.
 *
 * <p>The bank fields are free text except the IFSC and UPI ID, whose shapes are
 * fixed: a mistyped IFSC on a thousand printed vouchers sends parents to the
 * wrong branch, so it is caught here.
 */
public record FeeSettingsRequest(
        @NotNull(message = "Choose how late fees work") LateFeeMode lateFeeMode,

        @NotNull(message = "Late fee amount is required")
        @DecimalMin(value = "0.00", message = "The late fee cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Use at most two decimal places")
        BigDecimal lateFeeAmount,

        @Min(value = 0, message = "Grace days cannot be negative")
        @Max(value = 365, message = "Grace days cannot be more than 365")
        int lateFeeGraceDays,

        /** Null means no cap. */
        @DecimalMin(value = "0.01", message = "The maximum must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Use at most two decimal places")
        BigDecimal lateFeeMax,

        @Size(max = 120) String bankName,
        @Size(max = 120) String bankAccountName,
        @Size(max = 40)
        @Pattern(regexp = "^$|^[0-9 ]{6,40}$", message = "An account number is digits only")
        String bankAccountNumber,
        @Pattern(regexp = "^$|^[A-Za-z]{4}0[A-Za-z0-9]{6}$",
                message = "An IFSC looks like SBIN0001234")
        String bankIfsc,
        @Size(max = 120) String bankBranch,
        @Pattern(regexp = "^$|^[A-Za-z0-9._-]{2,60}@[A-Za-z]{2,20}$",
                message = "A UPI ID looks like school@okaxis")
        String upiId,
        @Size(max = 500) String voucherNote
) {
}
