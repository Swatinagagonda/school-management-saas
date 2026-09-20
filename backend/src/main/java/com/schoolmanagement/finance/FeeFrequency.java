package com.schoolmanagement.finance;



/** How often a structure item is charged. */
public enum FeeFrequency {

    MONTHLY,
    QUARTERLY,
    ANNUAL,
    /** Charged once for the whole session, on the first invoice. */
    ONE_TIME;

    /**
     * Whether this item belongs on the invoice for the given month.
     *
     * <p>Quarterly items land in the first month of each quarter and annual
     * and one-time items in the first month of the session, so a monthly run
     * picks up exactly the items due that month rather than smearing them
     * across every invoice.
     *
     * @param monthIndex 0-based month within the session, not the calendar year
     */
    public boolean billableInMonth(int monthIndex) {
        return switch (this) {
            case MONTHLY -> true;
            case QUARTERLY -> monthIndex % 3 == 0;
            case ANNUAL, ONE_TIME -> monthIndex == 0;
        };
    }
}
