package com.schoolmanagement.ai;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * A school's AI settings (V61). At most one row per school, made on first save; no row means the defaults: off,
 * sample answers, {@value #DEFAULT_MONTHLY_LIMIT} a month, student helper off. The key is stored only encrypted.
 */
@Entity
@Table(name = "ai_settings")
public class AiSettings extends TenantAware {

    public static final int DEFAULT_MONTHLY_LIMIT = 3000;

    /** SIMULATED: sample answers, nothing leaves the server. ANTHROPIC: the school's own key. */
    public enum Mode { SIMULATED, ANTHROPIC }

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 12)
    private Mode mode = Mode.SIMULATED;

    @Column(name = "api_key_enc", length = 600)
    private String apiKeyEnc;

    @Column(name = "api_key_last4", length = 4)
    private String apiKeyLast4;

    @Column(name = "student_helper_on", nullable = false)
    private boolean studentHelperOn;

    @Column(name = "monthly_limit", nullable = false)
    private int monthlyLimit = DEFAULT_MONTHLY_LIMIT;

    protected AiSettings() {
    }

    public static AiSettings defaults() {
        return new AiSettings();
    }

    public void change(boolean newEnabled, Mode newMode, boolean newStudentHelperOn, int newMonthlyLimit) {
        this.enabled = newEnabled;
        this.mode = newMode;
        this.studentHelperOn = newStudentHelperOn;
        this.monthlyLimit = newMonthlyLimit;
    }

    public void storeKey(String encrypted, String last4) {
        this.apiKeyEnc = encrypted;
        this.apiKeyLast4 = last4;
    }

    public void forgetKey() {
        this.apiKeyEnc = null;
        this.apiKeyLast4 = null;
        this.mode = Mode.SIMULATED;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Mode getMode() {
        return mode;
    }

    public String getApiKeyEnc() {
        return apiKeyEnc;
    }

    public String getApiKeyLast4() {
        return apiKeyLast4;
    }

    public boolean isStudentHelperOn() {
        return studentHelperOn;
    }

    public int getMonthlyLimit() {
        return monthlyLimit;
    }
}
