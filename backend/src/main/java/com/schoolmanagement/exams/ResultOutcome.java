package com.schoolmanagement.exams;

/**
 * A student's overall result for an exam: the one rule every place that shows
 * a result reads -- the results screen, the portal, the marksheet, the
 * tabulation sheet and the result report -- so none of them can disagree.
 */
public enum ResultOutcome {

    /** Every paper sat and passed, and the grade (if any) is a passing one. */
    PASS,

    /** Every paper sat, and at least one failed (or the grade is not a passing one). */
    FAIL,

    /**
     * A paper is marked Absent. There is no pass or fail and no position
     * until that paper's marks are entered (owner decision): a child who was
     * ill has not failed, and has not come anywhere either.
     */
    INCOMPLETE,

    /** No marks entered at all yet: no result. */
    NO_MARKS;

    /**
     * @param passedPapers papers sat and passed
     * @param failedPapers papers sat and failed
     * @param absentPapers papers marked absent
     * @param passingGrade whether the overall grade band is a passing one;
     *                     true when there is no band
     */
    public static ResultOutcome of(int passedPapers, int failedPapers, int absentPapers, boolean passingGrade) {
        if (absentPapers > 0) {
            return INCOMPLETE;
        }
        if (passedPapers + failedPapers == 0) {
            return NO_MARKS;
        }
        // Failing any single subject fails the result: how schools in this
        // market work; a percentage alone would let a strong student paper
        // over a subject they did not pass.
        return failedPapers == 0 && passingGrade ? PASS : FAIL;
    }

    /** Whether the student has a position among their section. */
    public boolean ranked() {
        return this == PASS || this == FAIL;
    }
}
