package com.schoolmanagement.finance.dto;

import java.util.UUID;

/**
 * One overdue family, with the debt split into ageing buckets (FEE-14).
 *
 * <p>Ageing is what makes a defaulters list actionable: a parent 90 days
 * behind needs a different conversation from one who is a week late.
 */
public record DefaulterRow(
        UUID studentId,
        String studentName,
        String admissionNumber,
        String className,
        String guardianPhone,
        int overdueInvoices,
        String totalOutstanding,
        String current0To30,
        String days31To60,
        String days61To90,
        String over90Days,
        int oldestDebtDays
) {
}
