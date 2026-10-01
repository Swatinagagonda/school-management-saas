package com.schoolmanagement.payroll;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A month in which a loan is not deducted from salary. */
@Entity
@Table(name = "staff_loan_skips")
public class StaffLoanSkip extends TenantAware {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "loan_id", nullable = false, updatable = false)
    private StaffLoan loan;

    @Column(name = "pay_period", nullable = false, length = 7, updatable = false)
    private String payPeriod;

    protected StaffLoanSkip() {
        // Required by JPA.
    }

    public StaffLoanSkip(StaffLoan loan, String payPeriod) {
        this.loan = loan;
        this.payPeriod = payPeriod;
    }

    public StaffLoan getLoan() {
        return loan;
    }

    public String getPayPeriod() {
        return payPeriod;
    }
}
