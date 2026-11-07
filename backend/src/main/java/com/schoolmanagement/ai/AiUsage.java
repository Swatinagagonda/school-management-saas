package com.schoolmanagement.ai;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.LocalDate;

/**
 * One request to the AI, for the school's log: who, what for, where it went
 * and how it ended. Never the text that was sent or received.
 */
@Entity
@Table(name = "ai_usage")
public class AiUsage extends TenantAware {

    public enum Outcome { OK, FAILED, BLOCKED, REFUSED }

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "user_name", length = 150)
    private String userName;

    @Enumerated(EnumType.STRING)
    @Column(name = "feature", nullable = false, length = 20)
    private AiFeature feature;

    @Column(name = "provider", nullable = false, length = 20)
    private String provider;

    @Column(name = "model", length = 80)
    private String model;

    @Column(name = "chars_sent", nullable = false)
    private int charsSent;

    @Column(name = "chars_received", nullable = false)
    private int charsReceived;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 15)
    private Outcome outcome;

    @Column(name = "used_on", nullable = false)
    private LocalDate usedOn;

    protected AiUsage() {
    }

    public AiUsage(Long userId, String userName, AiFeature feature, String provider, String model,
                   int charsSent, int charsReceived, Outcome outcome, LocalDate usedOn) {
        this.userId = userId;
        this.userName = userName;
        this.feature = feature;
        this.provider = provider;
        this.model = model;
        this.charsSent = charsSent;
        this.charsReceived = charsReceived;
        this.outcome = outcome;
        this.usedOn = usedOn;
    }

    public String getUserName() {
        return userName;
    }

    public AiFeature getFeature() {
        return feature;
    }

    public String getProvider() {
        return provider;
    }

    public String getModel() {
        return model;
    }

    public int getCharsSent() {
        return charsSent;
    }

    public int getCharsReceived() {
        return charsReceived;
    }

    public Outcome getOutcome() {
        return outcome;
    }

    public LocalDate getUsedOn() {
        return usedOn;
    }
}
