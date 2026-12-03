package com.schoolmanagement.platform.plan;

/**
 * A feature a plan can switch on or off (owner, 2026-11-07; AI came back for three portals on 2026-11-28). Stored by name
 * in {@code plans.features}, so a name must never change once used.
 */
public enum PlanFeature {
    ONLINE_PAYMENTS("Online fee payments"),
    PARENT_PORTAL("Parent and student portal"),
    /** Teacher drafts, the principal's summary and the student study helper (back 2026-11-28). */
    AI("AI for teachers, principal and students");

    private final String label;

    PlanFeature(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
