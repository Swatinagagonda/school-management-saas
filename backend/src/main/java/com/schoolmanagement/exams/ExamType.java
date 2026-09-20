package com.schoolmanagement.exams;

/** What kind of assessment this is. Mirrored by a CHECK constraint. */
public enum ExamType {

    /** A short class test. */
    TEST,

    QUIZ,

    MIDTERM,

    /** The end-of-session examination. */
    FINAL,

    /** A lab or performance assessment. */
    PRACTICAL
}
