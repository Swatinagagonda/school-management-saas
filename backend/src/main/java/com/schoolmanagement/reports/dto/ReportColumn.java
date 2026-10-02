package com.schoolmanagement.reports.dto;

/**
 * One column, with the alignment the hub should use.
 *
 * <p>Alignment travels with the column rather than being guessed per cell:
 * a numeric column whose value happens to be "-" still belongs right-aligned,
 * and a client inspecting each value would get that wrong on exactly the rows
 * where a tidy column matters most.
 *
 * <p>{@code money} marks an amount to the paisa, so an Excel export can make
 * it a number with two decimals rather than text, and a printout can show it
 * in rupees. Counts and percentages are numbers but not money.
 */
public record ReportColumn(String header, Align align, boolean money) {

    public enum Align {
        LEFT,
        RIGHT
    }

    public static ReportColumn text(String header) {
        return new ReportColumn(header, Align.LEFT, false);
    }

    public static ReportColumn number(String header) {
        return new ReportColumn(header, Align.RIGHT, false);
    }

    public static ReportColumn money(String header) {
        return new ReportColumn(header, Align.RIGHT, true);
    }
}
