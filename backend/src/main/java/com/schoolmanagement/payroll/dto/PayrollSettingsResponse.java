package com.schoolmanagement.payroll.dto;

import com.schoolmanagement.payroll.DayBasis;

public record PayrollSettingsResponse(DayBasis dayBasis, int latesPerDayCut) {
}
