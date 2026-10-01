package com.schoolmanagement.payroll.dto;

import java.util.UUID;

/**
 * A repayment just recorded: its receipt, to print straight away, and the
 * loan as it now stands.
 */
public record LoanRepaymentResponse(UUID id, String receiptNumber, LoanResponse loan) {
}
