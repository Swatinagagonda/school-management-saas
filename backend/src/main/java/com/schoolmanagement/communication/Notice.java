package com.schoolmanagement.communication;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.section.Section;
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
 * Something the school wrote for an audience (NOT-1, NOT-2).
 *
 * <p>A notice is editorial content. It is not the thing that lands in an
 * inbox -- publishing fans it out into one {@link Notification} per person,
 * and the notice itself survives as the published artefact. That separation
 * is why a notice can be archived without erasing what people were told.
 */
@Entity
@Table(name = "notices")
public class Notice extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "audience", nullable = false, length = 20)
    private NoticeAudience audience = NoticeAudience.ALL;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_class_id")
    private SchoolClass targetClass;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_section_id")
    private Section targetSection;

    @Column(name = "publish_from")
    private Instant publishFrom;

    @Column(name = "publish_until")
    private Instant publishUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private NoticeStatus status = NoticeStatus.DRAFT;

    @Column(name = "is_pinned", nullable = false)
    private boolean pinned;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "published_by")
    private Long publishedBy;

    protected Notice() {
        // Required by JPA.
    }

    public Notice(String title, String content, NoticeAudience audience) {
        this.title = title;
        this.content = content;
        this.audience = audience;
    }

    /**
     * Releases the notice (NOT-2).
     *
     * <p>{@code publishFrom} is filled in here when the author did not choose
     * one, because a PUBLISHED row without a window start cannot be ordered on
     * the board and the database refuses it for that reason.
     */
    public void publish(Long userId, Instant now) {
        this.status = NoticeStatus.PUBLISHED;
        this.publishedAt = now;
        this.publishedBy = userId;
        if (this.publishFrom == null) {
            this.publishFrom = now;
        }
    }

    public void archive() {
        this.status = NoticeStatus.ARCHIVED;
    }

    public boolean isPublished() {
        return status == NoticeStatus.PUBLISHED;
    }

    /**
     * Whether the notice is live right now (NOT-2).
     *
     * <p>Drafts are never current, and a published notice outside its window
     * is not current either -- it has expired rather than been withdrawn,
     * which is why the status does not change when the window closes.
     */
    public boolean isCurrentAt(Instant moment) {
        if (status != NoticeStatus.PUBLISHED) {
            return false;
        }
        if (publishFrom != null && moment.isBefore(publishFrom)) {
            return false;
        }
        return publishUntil == null || moment.isBefore(publishUntil);
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public NoticeAudience getAudience() {
        return audience;
    }

    public void setAudience(NoticeAudience audience) {
        this.audience = audience;
    }

    public SchoolClass getTargetClass() {
        return targetClass;
    }

    public void setTargetClass(SchoolClass targetClass) {
        this.targetClass = targetClass;
    }

    public Section getTargetSection() {
        return targetSection;
    }

    public void setTargetSection(Section targetSection) {
        this.targetSection = targetSection;
    }

    public Instant getPublishFrom() {
        return publishFrom;
    }

    public void setPublishFrom(Instant publishFrom) {
        this.publishFrom = publishFrom;
    }

    public Instant getPublishUntil() {
        return publishUntil;
    }

    public void setPublishUntil(Instant publishUntil) {
        this.publishUntil = publishUntil;
    }

    public NoticeStatus getStatus() {
        return status;
    }

    public boolean isPinned() {
        return pinned;
    }

    public void setPinned(boolean pinned) {
        this.pinned = pinned;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Long getPublishedBy() {
        return publishedBy;
    }
}
