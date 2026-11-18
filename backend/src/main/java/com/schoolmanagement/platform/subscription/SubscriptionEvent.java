package com.schoolmanagement.platform.subscription;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** One change the Super Admin made to a school, for its history. Never changed or removed. */
@Entity
@Table(name = "subscription_events")
public class SubscriptionEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "school_id", nullable = false, updatable = false)
    private Long schoolId;

    @Column(name = "action", nullable = false, length = 30, updatable = false)
    private String action;

    @Column(name = "detail", nullable = false, length = 500, updatable = false)
    private String detail;

    @Column(name = "done_by", length = 150, updatable = false)
    private String doneBy;

    @Column(name = "done_at", nullable = false, updatable = false)
    private Instant doneAt = Instant.now();

    protected SubscriptionEvent() {
    }

    public SubscriptionEvent(Long schoolId, String action, String detail, String doneBy) {
        this.schoolId = schoolId;
        this.action = action;
        this.detail = detail.length() > 500 ? detail.substring(0, 500) : detail;
        this.doneBy = doneBy;
    }

    public Long getSchoolId() {
        return schoolId;
    }

    public String getAction() {
        return action;
    }

    public String getDetail() {
        return detail;
    }

    public String getDoneBy() {
        return doneBy;
    }

    public Instant getDoneAt() {
        return doneAt;
    }
}
