package com.schoolmanagement.communication;

/**
 * Who a notice is for (NOT-1).
 *
 * <p>An audience is a <em>description</em>, not a list of people. It is
 * resolved to actual user accounts at publication time by
 * {@link AudienceResolver}, which is what lets the same stored notice mean
 * "the seven teachers we have today" and "the nine we have next term".
 *
 * <p>The family audiences -- {@link #PARENTS}, {@link #STUDENTS},
 * {@link #CLASS} and {@link #SECTION} -- reach portal accounts, and only
 * eligible ones: a guardian through a link with portal access, a student
 * through their own account. Until a school has enabled anyone, they resolve
 * to nobody, and the resolver says so rather than reporting a fan-out to an
 * empty list as a success.
 */
public enum NoticeAudience {

    /** Everyone who works here, plus every eligible portal account. */
    ALL,

    /** All staff accounts, teaching and non-teaching. */
    STAFF,

    /** Staff whose role is TEACHER. */
    TEACHERS,

    /** Guardians with portal access to a current student. */
    PARENTS,

    /** Current students with a portal account. */
    STUDENTS,

    /** Eligible guardians and students of one class, this session. */
    CLASS,

    /** Eligible guardians and students of one section, this session. */
    SECTION;

    /** Whether this audience needs a class or section to be meaningful. */
    public boolean requiresTarget() {
        return this == CLASS || this == SECTION;
    }
}
