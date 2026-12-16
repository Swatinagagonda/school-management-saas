package com.schoolmanagement.people.hiring;

import java.util.EnumSet;
import java.util.Set;

/**
 * Where a candidate stands (owner, 2026-12-15, step H1). Forward only: Applied, Shortlisted, Interview, Selected,
 * Offer sent, then Joined, which only the joining step sets (H3). Rejected or Withdrawn from any open stage. Joined,
 * Rejected and Withdrawn are final.
 */
public enum HiringStage {
    APPLIED,
    SHORTLISTED,
    INTERVIEW,
    SELECTED,
    OFFER_SENT,
    JOINED,
    REJECTED,
    WITHDRAWN;

    /** The stages a candidate can be moved to by hand from this one. */
    public Set<HiringStage> next() {
        if (!isOpen()) {
            return EnumSet.noneOf(HiringStage.class);
        }
        Set<HiringStage> next = EnumSet.of(REJECTED, WITHDRAWN);
        for (HiringStage later : values()) {
            if (later.ordinal() > ordinal() && later.ordinal() <= OFFER_SENT.ordinal()) {
                next.add(later);
            }
        }
        return next;
    }

    /** Still being considered. */
    public boolean isOpen() {
        return this != JOINED && this != REJECTED && this != WITHDRAWN;
    }

    /** Removed 12 months after reaching it (owner, 2026-12-15). */
    public boolean isRemovedAfterAYear() {
        return this == REJECTED || this == WITHDRAWN;
    }
}
