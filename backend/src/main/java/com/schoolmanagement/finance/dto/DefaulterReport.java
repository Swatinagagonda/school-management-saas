package com.schoolmanagement.finance.dto;

import java.time.LocalDate;
import java.util.List;

public record DefaulterReport(
        LocalDate asOf,
        int studentCount,
        String totalOutstanding,
        List<DefaulterRow> rows
) {
}
