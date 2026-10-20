package com.schoolmanagement.people.enquiry;

/**
 * Where an enquiry has got to. Mirrored by a CHECK constraint.
 *
 * <p>ADMITTED is never chosen by hand: it is set by admitting the child, in
 * the same transaction, so it always has a student behind it.
 */
public enum EnquiryStatus {
    NEW, CONTACTED, VISIT_BOOKED, ADMITTED, CLOSED;

    /** Still being followed up: neither admitted nor closed. */
    public boolean isOpen() {
        return this != ADMITTED && this != CLOSED;
    }
}
