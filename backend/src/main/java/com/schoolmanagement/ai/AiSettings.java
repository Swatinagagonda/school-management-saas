package com.schoolmanagement.ai;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** A school's AI switch and monthly limit. No row yet means off, 300 a month. */
@Entity
@Table(name = "ai_settings")
public class AiSettings extends TenantAware {

    public static final int DEFAULT_MONTHLY_LIMIT = 300;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "monthly_limit", nullable = false)
    private int monthlyLimit = DEFAULT_MONTHLY_LIMIT;

    protected AiSettings() {
    }

    public static AiSettings defaults() {
        return new AiSettings();
    }

    public void change(boolean newEnabled, int newMonthlyLimit) {
        this.enabled = newEnabled;
        this.monthlyLimit = newMonthlyLimit;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getMonthlyLimit() {
        return monthlyLimit;
    }
}
