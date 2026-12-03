package com.schoolmanagement.ai;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.LocalDate;

/**
 * One AI request (V61): the portal, the feature, how it ended and the school's date. On purpose it has no user, no
 * text and nothing about a student, so it cannot be used to profile anyone.
 */
@Entity
@Table(name = "ai_usage")
public class AiUsage extends TenantAware {

    public enum Outcome { OK, FAILED, BLOCKED, REFUSED }

    @Enumerated(EnumType.STRING)
    @Column(name = "portal", nullable = false, length = 12)
    private AiPortal portal;

    @Enumerated(EnumType.STRING)
    @Column(name = "feature", nullable = false, length = 24)
    private AiFeature feature;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 10)
    private Outcome outcome;

    @Column(name = "simulated", nullable = false)
    private boolean simulated;

    @Column(name = "used_on", nullable = false)
    private LocalDate usedOn;

    protected AiUsage() {
    }

    public AiUsage(AiFeature feature, Outcome outcome, boolean simulated, LocalDate usedOn) {
        this.portal = feature.portal();
        this.feature = feature;
        this.outcome = outcome;
        this.simulated = simulated;
        this.usedOn = usedOn;
    }

    public AiPortal getPortal() {
        return portal;
    }

    public AiFeature getFeature() {
        return feature;
    }

    public Outcome getOutcome() {
        return outcome;
    }

    public boolean isSimulated() {
        return simulated;
    }

    public LocalDate getUsedOn() {
        return usedOn;
    }
}
