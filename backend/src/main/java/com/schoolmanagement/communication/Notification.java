package com.schoolmanagement.communication;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One person's copy of something worth knowing (NOT-3, NOT-4).
 *
 * <p><strong>The text is copied in, not joined.</strong> A notification is a
 * record of what someone was told at the time they were told it. Rendering the
 * inbox from the live notice would mean an edit silently rewrote history in
 * forty people's inboxes, and "I never got told that" becomes unanswerable.
 *
 * <p>{@code entityType}/{@code entityId} are a loose pair rather than a
 * foreign key, deliberately: a notification about an invoice must survive that
 * invoice being voided and deleted.
 */
@Entity
@Table(name = "notifications")
public class Notification extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    /**
     * The recipient, by database id rather than as a {@code @ManyToOne}.
     *
     * <p>A fan-out writes one row per recipient and never needs the user
     * object; mapping the association would load a User per notification on
     * every inbox read for nothing.
     */
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private NotificationType type;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "body", nullable = false, columnDefinition = "TEXT")
    private String body;

    /** Relative path only; the database CHECK enforces the leading slash. */
    @Column(name = "link", length = 300)
    private String link;

    @Column(name = "entity_type", length = 40)
    private String entityType;

    @Column(name = "entity_id")
    private Long entityId;

    @Column(name = "read_at")
    private Instant readAt;

    protected Notification() {
        // Required by JPA.
    }

    public Notification(Long userId, NotificationType type, String title, String body) {
        this.userId = userId;
        this.type = type;
        this.title = title;
        this.body = body;
    }

    public Notification about(String entityType, Long entityId, String link) {
        this.entityType = entityType;
        this.entityId = entityId;
        this.link = link;
        return this;
    }

    /**
     * Marks the notification read.
     *
     * <p>Idempotent on purpose: the first read is the one that counts, and
     * re-reading should not keep moving the timestamp forward.
     */
    public void markRead(Instant now) {
        if (this.readAt == null) {
            this.readAt = now;
        }
    }

    public boolean isRead() {
        return readAt != null;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Long getUserId() {
        return userId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public String getLink() {
        return link;
    }

    public String getEntityType() {
        return entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public Instant getReadAt() {
        return readAt;
    }
}
