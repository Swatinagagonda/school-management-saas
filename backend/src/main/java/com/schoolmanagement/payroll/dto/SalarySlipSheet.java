package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.finance.dto.Letterhead;

import java.util.List;

/** Salary slips ready to print: the letterhead once, then each slip with its net pay in words. */
public record SalarySlipSheet(Letterhead school, List<Slip> slips) {

    /** @param netInWords null when the school does not pay in rupees */
    public record Slip(SalarySlipResponse slip, String netInWords) {
    }
}
