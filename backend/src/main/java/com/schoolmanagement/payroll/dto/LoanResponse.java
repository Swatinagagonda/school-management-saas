package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.finance.PaymentMethod;
import com.schoolmanagement.payroll.StaffLoanStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A staff loan and where its repayment stands.
 *
 * @param repaid    from issued and paid slips, and by hand
 * @param remaining the amount less what has been repaid
 */
public record LoanResponse(
        UUID id,
        String loanNumber,
        StaffLoanStatus status,
        UUID staffId,
        String staffName,
        String employeeNumber,
        String designation,
        String photoUrl,
        String amount,
        String instalment,
        String startPeriod,
        String reason,
        String repaid,
        String remaining,
        Instant requestedAt,
        Instant approvedAt,
        LocalDate disbursedOn,
        PaymentMethod disbursementMethod,
        String disbursementReference,
        String decisionNote,
        Instant closedAt,
        /** The signed-in user's own loan: someone else must approve it or record a repayment. */
        boolean yours
) {
}
