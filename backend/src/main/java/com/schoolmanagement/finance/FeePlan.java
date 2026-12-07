package com.schoolmanagement.finance;

/**
 * How a student pays a class fee list of yearly amounts (owner, 2026-12-07; V79).
 *
 * <p>Only lists switched to "amounts are yearly" use a plan; every other list is billed per charge, as always.
 */
public enum FeePlan {
    /** The year in the school's number of billing months, one part a month from the school year's start. */
    MONTHLY("Monthly"),
    /** The year in two halves, due on the two term dates the school sets. */
    TWO_TERMS("Two terms"),
    /** The whole year at once, with the first bill. */
    YEARLY("Yearly"),
    /** Parts typed in for one family: amounts and due dates (step 6). */
    OWN("Own plan");

    private final String label;

    FeePlan(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
