package com.schoolmanagement.dashboard.dto;

import java.time.LocalDate;

/**
 * Self collection on the dashboard (Admin access, owner 2026-12-01): only the fees the signed-in person collected.
 * Amounts are exact strings, as everywhere money is sent; reversals of their receipts are already subtracted.
 *
 * @param yearStart the financial year's first day (1 April)
 */
public record MyCollection(LocalDate today, LocalDate yearStart, MoneyFigures.Period collected) {
}
