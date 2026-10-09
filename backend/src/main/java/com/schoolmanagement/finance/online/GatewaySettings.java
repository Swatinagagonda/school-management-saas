package com.schoolmanagement.finance.online;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * A school's own Razorpay account (owner decision): the key id, and the key
 * secret and webhook secret encrypted by {@link SecretBox}. At most one row
 * per school; none means online payments are off.
 */
@Entity
@Table(name = "payment_gateway_settings")
public class GatewaySettings extends TenantAware {

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    /** Live keys (rzp_live_) move real money, and are used only when this is on. */
    @Column(name = "live_allowed", nullable = false)
    private boolean liveAllowed;

    @Column(name = "key_id", length = 60)
    private String keyId;

    @Column(name = "key_secret_enc", length = 500)
    private String keySecretEnc;

    @Column(name = "webhook_secret_enc", length = 500)
    private String webhookSecretEnc;

    /** A live key, which moves real money. */
    public boolean isLiveKey() {
        return keyId != null && keyId.startsWith("rzp_live_");
    }

    /** Whether payments can be taken now: on, keys set, and a live key only when allowed. */
    public boolean ready() {
        return enabled && keyId != null && keySecretEnc != null && webhookSecretEnc != null
                && (!isLiveKey() || liveAllowed);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isLiveAllowed() {
        return liveAllowed;
    }

    public void setLiveAllowed(boolean liveAllowed) {
        this.liveAllowed = liveAllowed;
    }

    public String getKeyId() {
        return keyId;
    }

    public void setKeyId(String keyId) {
        this.keyId = keyId;
    }

    public String getKeySecretEnc() {
        return keySecretEnc;
    }

    public void setKeySecretEnc(String keySecretEnc) {
        this.keySecretEnc = keySecretEnc;
    }

    public String getWebhookSecretEnc() {
        return webhookSecretEnc;
    }

    public void setWebhookSecretEnc(String webhookSecretEnc) {
        this.webhookSecretEnc = webhookSecretEnc;
    }
}
