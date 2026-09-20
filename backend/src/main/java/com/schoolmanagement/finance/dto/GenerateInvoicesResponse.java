package com.schoolmanagement.finance.dto;

import java.util.List;

/**
 * The outcome of a generation run.
 *
 * <p>{@code skipped} is reported prominently because it is how FEE-5 is
 * observable: re-running the same period must generate nothing and skip
 * everyone, and an operator needs to see that rather than guess.
 */
public record GenerateInvoicesResponse(
        String billingPeriod,
        int generated,
        int skippedAlreadyInvoiced,
        int skippedNoStructure,
        String totalBilled,
        /** Students that could not be billed, with the reason. */
        List<String> warnings
) {
}
