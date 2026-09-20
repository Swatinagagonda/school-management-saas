package com.schoolmanagement.academics.subject;

/** Mirrored by a CHECK constraint on subjects.subject_type. */
public enum SubjectType {

    /** Everyone in the class studies it. */
    CORE,

    /** Chosen by the student; not every enrolment includes it. */
    ELECTIVE,

    /** Non-examined: sport, music, clubs. */
    ACTIVITY;

    /** Whether marks are normally recorded for this subject. */
    public boolean isExaminable() {
        return this != ACTIVITY;
    }
}
