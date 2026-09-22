package com.schoolmanagement.communication;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One attempt to get one notification through one channel (NOT-5).
 *
 * <p>This table is why adding email later touches no producer. The thing that
 * decides "this happened, tell these people" writes {@link Notification}s; the
 * thing that decides "and here is how it reaches them" writes these. Neither
 * knows about the other's concerns.
 */
@Entity
@Table(name = "notification_deliveries")
public class NotificationDelivery extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false, updatable = false)
    private Notification notification;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 20)
    private DeliveryChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DeliveryStatus status = DeliveryStatus.PENDING;

    @Column(name = "provider_message_id", length = 120)
    private String providerMessageId;

    @Column(name = "error", length = 500)
    private String error;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected NotificationDelivery() {
        // Required by JPA.
    }

    public NotificationDelivery(Notification notification, DeliveryChannel channel) {
        this.notification = notification;
        this.channel = channel;
    }

    /** The message really went. The database refuses SENT without a timestamp. */
    public void sent(String providerMessageId, Instant now) {
        this.status = DeliveryStatus.SENT;
        this.providerMessageId = providerMessageId;
        this.sentAt = now;
        this.error = null;
    }

    public void failed(String reason) {
        this.status = DeliveryStatus.FAILED;
        this.error = truncate(reason);
    }

    /** Not attempted, and deliberately so -- no provider is configured. */
    public void skipped(String reason) {
        this.status = DeliveryStatus.SKIPPED;
        this.error = truncate(reason);
    }

    private static String truncate(String reason) {
        if (reason == null || reason.length() <= 500) {
            return reason;
        }
        return reason.substring(0, 500);
    }

    public UUID getUuid() {
        return uuid;
    }

    public Notification getNotification() {
        return notification;
    }

    public DeliveryChannel getChannel() {
        return channel;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public String getProviderMessageId() {
        return providerMessageId;
    }

    public String getError() {
        return error;
    }

    public Instant getSentAt() {
        return sentAt;
    }
}
