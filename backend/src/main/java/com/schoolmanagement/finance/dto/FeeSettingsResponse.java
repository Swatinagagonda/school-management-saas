package com.schoolmanagement.finance.dto;

import com.schoolmanagement.finance.LateFeeMode;

/**
 * The school's fee settings. Amounts are strings, as everywhere in this module.
 *
 * @param lateFeeMax null when the fine has no cap
 */
public record FeeSettingsResponse(
        LateFeeMode lateFeeMode,
        String lateFeeAmount,
        int lateFeeGraceDays,
        String lateFeeMax,
        String bankName,
        String bankAccountName,
        String bankAccountNumber,
        String bankIfsc,
        String bankBranch,
        String upiId,
        String voucherNote
) {
}
