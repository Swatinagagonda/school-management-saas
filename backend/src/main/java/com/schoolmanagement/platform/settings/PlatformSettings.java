package com.schoolmanagement.platform.settings;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * The Super Admin's own numbers, one row (owner, 2026-11-07): the trial a new
 * school gets, the grace after a plan ends before the school turns read-only,
 * and how early "Your plan ends in N days" shows.
 */
@Entity
@Table(name = "platform_settings")
public class PlatformSettings {

    @Id
    @Column(name = "id")
    private Short id = 1;

    @Column(name = "default_trial_days", nullable = false)
    private int defaultTrialDays = 14;

    @Column(name = "grace_days", nullable = false)
    private int graceDays = 7;

    @Column(name = "warning_days", nullable = false)
    private int warningDays = 14;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    protected PlatformSettings() {
    }

    public void change(int trialDays, int grace, int warning, String by) {
        this.defaultTrialDays = trialDays;
        this.graceDays = grace;
        this.warningDays = warning;
        this.updatedAt = Instant.now();
        this.updatedBy = by;
    }

    public int getDefaultTrialDays() {
        return defaultTrialDays;
    }

    public int getGraceDays() {
        return graceDays;
    }

    public int getWarningDays() {
        return warningDays;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}
