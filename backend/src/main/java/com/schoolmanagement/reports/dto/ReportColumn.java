package com.schoolmanagement.reports.dto;

/**
 * One column, with the alignment the hub should use.
 *
 * <p>Alignment travels with the column rather than being guessed per cell:
 * a numeric column whose value happens to be "-" still belongs right-aligned,
 * and a client inspecting each value would get that wrong on exactly the rows
 * where a tidy column matters most.
 */
public record ReportColumn(String header, Align align) {

    public enum Align {
        LEFT,
        RIGHT
    }

    public static ReportColumn text(String header) {
        return new ReportColumn(header, Align.LEFT);
    }

    public static ReportColumn number(String header) {
        return new ReportColumn(header, Align.RIGHT);
    }
}
