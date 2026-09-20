package com.schoolmanagement.finance;

/** What kind of charge a fee head represents. */
public enum FeeHeadType {

    /** Billed every period: tuition, transport. */
    RECURRING,

    /** Billed once: admission, security deposit. */
    ONE_TIME,

    /** Billed only to students who opt in: an excursion, a club. */
    OPTIONAL;

    /**
     * Whether bulk generation includes this head automatically.
     *
     * <p>OPTIONAL is excluded: billing every child for a trip half of them
     * are not going on is exactly the error that erodes trust in the ledger.
     */
    public boolean isAutomaticallyBilled() {
        return this != OPTIONAL;
    }
}
