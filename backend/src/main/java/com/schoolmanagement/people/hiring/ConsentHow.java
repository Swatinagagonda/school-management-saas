package com.schoolmanagement.people.hiring;

/** How a candidate agreed to the school's notice (DPDP Act, 2023; V88). */
public enum ConsentHow {
    /** Ticked the box on the apply link. */
    APPLY_LINK,
    /** Signed the notice on a paper form. */
    ON_PAPER,
    /** Agreed by email. */
    BY_EMAIL,
    /** Agreed in person, at the school. */
    IN_PERSON,
    /** Agreed on the phone. */
    BY_PHONE
}
