package com.schoolmanagement.messaging;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * One parent alert on its way to a phone: written when the alert is raised,
 * then worked through by {@link MessageSender}. The row is the record of what
 * was sent, to which number, and what became of it.
 */
@Entity
@Table(name = "message_outbox")
public class OutboxMessage extends TenantAware {

    @Column(name = "uuid", nullable = false, updatable = false, unique = true)
    private UUID uuid = UUID.randomUUID();

    @Enumerated(EnumType.STRING)
    @Column(name = "alert", nullable = false, updatable = false, length = 30)
    private ParentAlert alert;

    @Column(name = "student_id", updatable = false)
    private Long studentId;

    @Column(name = "guardian_id")
    private Long guardianId;

    @Column(name = "recipient_name", length = 170)
    private String recipientName;

    @Column(name = "phone", length = 30)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 12)
    private MessageChannel channel;

    @Column(name = "body", nullable = false, updatable = false, length = 1000)
    private String body;

    @Column(name = "dedupe_key", nullable = false, updatable = false, length = 120)
    private String dedupeKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private OutboxStatus status;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "provider", length = 30)
    private String provider;

    @Column(name = "provider_message_id", length = 120)
    private String providerMessageId;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "send_after", nullable = false)
    private Instant sendAfter;

    @Column(name = "handed_over_at")
    private Instant handedOverAt;

    protected OutboxMessage() {
        // Required by JPA.
    }

    public OutboxMessage(ParentAlert alert, Long studentId, String dedupeKey, String body) {
        this.alert = alert;
        this.studentId = studentId;
        this.dedupeKey = dedupeKey;
        this.body = body;
    }

    /** Ready to go to {@code phone} by {@code channel}, not before {@code sendAfter}. */
    void queue(Long guardianId, String recipientName, String phone, MessageChannel channel, Instant sendAfter) {
        this.guardianId = guardianId;
        this.recipientName = recipientName;
        this.phone = phone;
        this.channel = channel;
        this.status = OutboxStatus.QUEUED;
        this.detail = null;
        this.attempts = 0;
        this.sendAfter = sendAfter;
    }

    /** Will not be sent, and why. */
    void skip(Long guardianId, String recipientName, String phone, MessageChannel channel, String why, Instant now) {
        this.guardianId = guardianId;
        this.recipientName = recipientName;
        this.phone = phone;
        this.channel = channel;
        skip(why, now);
    }

    void skip(String why, Instant now) {
        this.status = OutboxStatus.SKIPPED;
        this.detail = why;
        if (this.sendAfter == null) {
            this.sendAfter = now;
        }
    }

    /** Claimed by the sender: one more attempt, handed over now. */
    void claim(Instant now) {
        this.status = OutboxStatus.SENDING;
        this.attempts++;
        this.handedOverAt = now;
    }

    void sent(String provider, String providerMessageId) {
        this.status = OutboxStatus.SENT;
        this.provider = provider;
        this.providerMessageId = providerMessageId;
        this.detail = null;
    }

    void test(String provider) {
        this.status = OutboxStatus.TEST;
        this.provider = provider;
        this.detail = "Test mode: nothing was sent";
    }

    /** Back in the queue for another try at {@code retryAt}. */
    void retry(String provider, String why, Instant retryAt) {
        this.status = OutboxStatus.QUEUED;
        this.provider = provider;
        this.detail = why;
        this.sendAfter = retryAt;
    }

    void failed(String provider, String why) {
        this.status = OutboxStatus.FAILED;
        this.provider = provider;
        this.detail = why;
    }

    public UUID getUuid() {
        return uuid;
    }

    public ParentAlert getAlert() {
        return alert;
    }

    public Long getStudentId() {
        return studentId;
    }

    public Long getGuardianId() {
        return guardianId;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public String getPhone() {
        return phone;
    }

    public MessageChannel getChannel() {
        return channel;
    }

    public String getBody() {
        return body;
    }

    public String getDedupeKey() {
        return dedupeKey;
    }

    public OutboxStatus getStatus() {
        return status;
    }

    public String getDetail() {
        return detail;
    }

    public String getProvider() {
        return provider;
    }

    public String getProviderMessageId() {
        return providerMessageId;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getSendAfter() {
        return sendAfter;
    }

    public Instant getHandedOverAt() {
        return handedOverAt;
    }
}
