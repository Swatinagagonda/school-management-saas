package com.schoolmanagement.ai;

/** What the AI was asked to do, for the usage record. Stored by name, so a name must never change once used. */
public enum AiFeature {
    // Teacher
    QUESTIONS(AiPortal.TEACHER),
    MCQ(AiPortal.TEACHER),
    HOMEWORK(AiPortal.TEACHER),
    LESSON_PLAN(AiPortal.TEACHER),
    // Principal
    DAILY_SUMMARY(AiPortal.PRINCIPAL),
    PRINCIPAL_QUESTION(AiPortal.PRINCIPAL),
    // Student
    EXPLAIN(AiPortal.STUDENT),
    PRACTICE(AiPortal.STUDENT),
    REVISION_PLAN(AiPortal.STUDENT);

    private final AiPortal portal;

    AiFeature(AiPortal portal) {
        this.portal = portal;
    }

    public AiPortal portal() {
        return portal;
    }
}
