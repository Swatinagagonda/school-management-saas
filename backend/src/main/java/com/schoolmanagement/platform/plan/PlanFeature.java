package com.schoolmanagement.platform.plan;

/**
 * A feature a plan can switch on or off (owner, 2026-11-07; the AI assistant was removed the same day). Stored by name
 * in {@code plans.features}, so a name must never change once used.
 */
public enum PlanFeature {
    ONLINE_PAYMENTS("Online fee payments"),
    PARENT_PORTAL("Parent and student portal");

    private final String label;

    PlanFeature(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
