package com.schoolmanagement.messaging;

/** The alerts a primary guardian's phone receives. Mirrored by a CHECK constraint. */
public enum ParentAlert {

    /** The child was marked absent (the school's "tell guardians on absence" setting must be on too). */
    ABSENCE,

    /** A fee is due in a few days. */
    FEE_DUE_SOON,

    /** A fee is past its due date and unpaid. */
    FEE_OVERDUE,

    /** An exam's results were published. No marks are in the message. */
    RESULTS_PUBLISHED,

    /** A fee paid online was received and recorded: the receipt number (STEP 2C-b). */
    PAYMENT_RECEIVED,

    /** Homework due on the next school day, each evening; or one urgent homework, sent at once (owner, 2026-11-06). */
    HOMEWORK
}
