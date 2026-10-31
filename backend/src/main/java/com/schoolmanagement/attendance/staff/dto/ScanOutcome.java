package com.schoolmanagement.attendance.staff.dto;

/** What a scan did. Every one of these is an ordinary answer, not an error. */
public enum ScanOutcome {
    /** Checked in now, on time or late. */
    MARKED,
    /** Already at school today: nothing changed. */
    ALREADY_MARKED,
    /** Not one of this school's cards, or a card that has been replaced. */
    UNKNOWN_CARD,
    /** The card belongs to someone who no longer works here, or is not active. */
    NOT_ACTIVE,
    /** The phone is not at school (network or location check). */
    BLOCKED,
    /** The office switched this card off. */
    CARD_SWITCHED_OFF,
    /** An old printed check-in card, after the school stopped accepting them. */
    OLD_CARD
}
