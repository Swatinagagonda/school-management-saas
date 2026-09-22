package com.schoolmanagement.communication;

/**
 * Who a notice is for (NOT-1).
 *
 * <p>An audience is a <em>description</em>, not a list of people. It is
 * resolved to actual user accounts at publication time by
 * {@link AudienceResolver}, which is what lets the same stored notice mean
 * "the seven teachers we have today" and "the nine we have next term".
 *
 * <p>{@link #PARENTS} and {@link #STUDENTS} resolve to nobody at present:
 * those roles are deferred (ADR-010) and neither {@code guardians} nor
 * {@code students} carries a {@code user_id}, so there is no account to
 * deliver to. They are kept here rather than removed because the notice is
 * still a real editorial act -- the school wrote something for parents -- and
 * because when the portal lands, only the resolver changes.
 */
public enum NoticeAudience {

    /** Everyone with an account in the school. */
    ALL(false),

    /** All staff accounts, teaching and non-teaching. */
    STAFF(false),

    /** Staff whose role is TEACHER. */
    TEACHERS(false),

    /** Guardians of enrolled students. No accounts yet. */
    PARENTS(true),

    /** Enrolled students. No accounts yet. */
    STUDENTS(true),

    /** Guardians and students of one class. No accounts yet. */
    CLASS(true),

    /** Guardians and students of one section. No accounts yet. */
    SECTION(true);

    private final boolean awaitingPortal;

    NoticeAudience(boolean awaitingPortal) {
        this.awaitingPortal = awaitingPortal;
    }

    /**
     * Whether this audience is made up of people who cannot yet hold an
     * account.
     *
     * <p>Drives the honest empty case: the API reports zero recipients and
     * says why, rather than reporting a successful fan-out to nobody.
     */
    public boolean isAwaitingPortal() {
        return awaitingPortal;
    }

    /** Whether this audience needs a class or section to be meaningful. */
    public boolean requiresTarget() {
        return this == CLASS || this == SECTION;
    }
}
