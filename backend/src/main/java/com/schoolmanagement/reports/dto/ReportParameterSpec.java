package com.schoolmanagement.reports.dto;

/**
 * One input a report accepts, described well enough for a UI to render it.
 *
 * <p>The report hub is a single screen for five reports, so it cannot contain
 * a hand-written form per report. It reads the catalogue and builds the form
 * from these, which means adding a report later needs no frontend change --
 * and, more usefully, makes it impossible for the form and the endpoint to
 * disagree about what the report takes.
 *
 * @param name     the query parameter this maps to
 * @param label    what the form shows next to the control
 * @param kind     which control to render, and what to populate it from
 * @param required whether the report refuses to run without it
 * @param help     an optional hint shown under the control
 */
public record ReportParameterSpec(
        String name,
        String label,
        Kind kind,
        boolean required,
        String help
) {

    /**
     * The control a parameter needs.
     *
     * <p>Kinds name a <em>domain</em> concept rather than a widget: {@code CLASS}
     * says "choose a class", leaving the UI to decide it is a select populated
     * from the academics endpoint. A kind of {@code SELECT} would have pushed
     * the question of what to put in it back onto the client.
     */
    public enum Kind {
        DATE,
        CLASS,
        SECTION,
        EXAM,
        STUDENT_STATUS,
        /** A calendar month, yyyy-MM. */
        MONTH,
        /** Free text, such as an expense category. */
        TEXT
    }

    public static ReportParameterSpec required(String name, String label, Kind kind, String help) {
        return new ReportParameterSpec(name, label, kind, true, help);
    }

    public static ReportParameterSpec optional(String name, String label, Kind kind, String help) {
        return new ReportParameterSpec(name, label, kind, false, help);
    }
}
