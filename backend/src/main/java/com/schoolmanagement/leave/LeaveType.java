package com.schoolmanagement.leave;

import java.util.Set;

/**
 * What the leave is for. Mirrored by {@code ck_leave_requests_type}.
 *
 * <p>Sick leave may be asked for after the fact, because nobody plans being
 * ill; every other kind is asked for in advance (from today on).
 */
public enum LeaveType {
    SICK(Set.of(LeaveKind.STAFF, LeaveKind.STUDENT)),
    CASUAL(Set.of(LeaveKind.STAFF)),
    PERSONAL(Set.of(LeaveKind.STAFF)),
    /** A wedding, a festival at home: a family's reason for a child's day off. */
    FAMILY(Set.of(LeaveKind.STUDENT)),
    OTHER(Set.of(LeaveKind.STAFF, LeaveKind.STUDENT));

    private final Set<LeaveKind> kinds;

    LeaveType(Set<LeaveKind> kinds) {
        this.kinds = kinds;
    }

    /** Whether this type can be asked for by this kind of request. */
    public boolean allowedFor(LeaveKind kind) {
        return kinds.contains(kind);
    }

    /** Whether it may start before today. */
    public boolean mayBeBackdated() {
        return this == SICK;
    }

    /** "Sick", "Casual", ... */
    public String label() {
        return name().charAt(0) + name().substring(1).toLowerCase();
    }
}
