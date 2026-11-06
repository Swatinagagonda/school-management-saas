package com.schoolmanagement.homework;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.subject.Subject;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Homework a teacher set for one subject of a class, for one or more of its sections (owner, 2026-11-06).
 * No grading, no hand-in, no mark-as-done.
 */
@Entity
@Table(name = "homework")
public class Homework extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false, updatable = false)
    private Subject subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "posted_by_staff_id", nullable = false, updatable = false)
    private Staff postedBy;

    @Column(name = "body", nullable = false, length = 4000)
    private String body;

    @Column(name = "due_on", nullable = false)
    private LocalDate dueOn;

    /** When the teacher sent it to families at once as urgent; it is then left out of the evening message. */
    @Column(name = "sent_now_at")
    private java.time.Instant sentNowAt;

    protected Homework() {
    }

    public Homework(AcademicSession session, SchoolClass schoolClass, Subject subject, Staff postedBy,
                    String body, LocalDate dueOn) {
        this.session = session;
        this.schoolClass = schoolClass;
        this.subject = subject;
        this.postedBy = postedBy;
        this.body = body;
        this.dueOn = dueOn;
    }

    public UUID getUuid() {
        return uuid;
    }

    public AcademicSession getSession() {
        return session;
    }

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }

    public Subject getSubject() {
        return subject;
    }

    public Staff getPostedBy() {
        return postedBy;
    }

    public String getBody() {
        return body;
    }

    public LocalDate getDueOn() {
        return dueOn;
    }

    public java.time.Instant getSentNowAt() {
        return sentNowAt;
    }

    public void markSentNow(java.time.Instant at) {
        this.sentNowAt = at;
    }

    public void change(String body, LocalDate dueOn) {
        this.body = body;
        this.dueOn = dueOn;
    }
}
