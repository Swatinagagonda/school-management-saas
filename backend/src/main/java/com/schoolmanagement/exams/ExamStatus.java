package com.schoolmanagement.exams;

/**
 * Where an exam stands.
 *
 * <p>The transitions are deliberately one-way towards PUBLISHED. Results that
 * a parent has already seen must not quietly revert to a draft and change
 * underneath them.
 */
public enum ExamStatus {

    /** Being set up. Papers may be added and removed freely. */
    DRAFT,

    /** Papers are fixed and dated; marks entry has not begun. */
    SCHEDULED,

    /** Being sat, or being marked. */
    ONGOING,

    /** All marks in, awaiting release. */
    COMPLETED,

    /**
     * Released to parents and students (EXM-8).
     *
     * <p>Terminal. Marks become read-only, because a number a family has
     * already been shown is a commitment.
     */
    PUBLISHED;

    /** Whether marks may still be entered or changed. */
    public boolean acceptsMarks() {
        return this != PUBLISHED;
    }

    /**
     * Whether this status may move to {@code next}.
     *
     * <p>Free movement among the working states, because a school genuinely
     * does go back and forth while an exam is running. The one-way rule is at
     * PUBLISHED.
     */
    public boolean canTransitionTo(ExamStatus next) {
        if (this == PUBLISHED) {
            return false;
        }
        return next != PUBLISHED;
    }
}
