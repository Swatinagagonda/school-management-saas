package com.schoolmanagement.exams;

import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An assessment event: "Mid-Term 2026" (EXM-1).
 *
 * <p>Holds no collection of papers. The schedules are queried explicitly, in
 * keeping with the rest of this codebase -- an exam for a large school has a
 * paper per class per subject, which is a graph nothing should load by
 * accident.
 */
@Entity
@Table(name = "exams")
public class Exam extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "exam_type", nullable = false, length = 20)
    private ExamType examType = ExamType.TEST;

    /**
     * Contribution to a cumulative report.
     *
     * <p>Carried now so EXM-10 (term-weighted reports, v1.1) needs no
     * migration. Nothing in v1.0 computes with it.
     */
    @Column(name = "weightage", nullable = false, precision = 5, scale = 2)
    private BigDecimal weightage = new BigDecimal("100.00");

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ExamStatus status = ExamStatus.DRAFT;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "published_by")
    private Long publishedBy;

    protected Exam() {
        // Required by JPA.
    }

    public Exam(AcademicSession session, String name, ExamType examType,
                LocalDate startDate, LocalDate endDate) {
        this.session = session;
        this.name = name;
        this.examType = examType;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    /**
     * Releases results to families (EXM-8).
     *
     * <p>One-way. Marks become read-only afterwards, because a number a family
     * has already been shown is a commitment, not a draft.
     */
    public void publish(Long userId) {
        this.status = ExamStatus.PUBLISHED;
        this.publishedAt = Instant.now();
        this.publishedBy = userId;
    }

    public boolean isPublished() {
        return status == ExamStatus.PUBLISHED;
    }

    public boolean acceptsMarks() {
        return status.acceptsMarks();
    }

    public UUID getUuid() {
        return uuid;
    }

    public AcademicSession getSession() {
        return session;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public ExamType getExamType() {
        return examType;
    }

    public void setExamType(ExamType examType) {
        this.examType = examType;
    }

    public BigDecimal getWeightage() {
        return weightage;
    }

    public void setWeightage(BigDecimal weightage) {
        this.weightage = weightage;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public ExamStatus getStatus() {
        return status;
    }

    public void setStatus(ExamStatus status) {
        this.status = status;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Long getPublishedBy() {
        return publishedBy;
    }
}
