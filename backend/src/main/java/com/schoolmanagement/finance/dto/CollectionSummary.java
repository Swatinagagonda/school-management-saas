package com.schoolmanagement.finance.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Income and expenditure over a range: the whole of the simple ledger
 * (assumption A5).
 *
 * @param netPosition collected minus spent -- NOT profit, which would require
 *                    accruals this module deliberately does not model
 */
public record CollectionSummary(
        LocalDate from,
        LocalDate to,
        String billed,
        String collected,
        String outstanding,
        String expenses,
        String netPosition,
        Map<String, String> collectedByMethod,
        List<CategoryTotal> expensesByCategory
) {

    public record CategoryTotal(String category, String amount) {
    }
}
