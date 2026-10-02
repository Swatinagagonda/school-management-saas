package com.schoolmanagement.dashboard.dto;

/** Head counts for the dashboard, split the way a school reports them. */
public final class PeopleFigures {

    private PeopleFigures() {
    }

    /**
     * Active students by gender, and the parents behind them.
     *
     * @param parents          parents and guardians of active students, each once
     * @param parentsWithLogin of those, how many can sign in to the portal
     */
    public record Students(long total, long boys, long girls, long other,
                           long parents, long parentsWithLogin) {
    }

    /** Active staff by gender. */
    public record Staff(long total, long male, long female, long other) {
    }
}
