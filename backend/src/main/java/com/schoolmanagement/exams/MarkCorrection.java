package com.schoolmanagement.exams;

import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One change to a mark on a published exam: who, when, from what, to what,
 * and why. Written once and never changed -- the application's database role
 * cannot update or delete these rows (V27).
 */
@Entity
@Table(name = "mark_corrections")
public class MarkCorrection extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_result_id", nullable = false, updatable = false)
    private ExamResult examResult;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exam_id", nullable = false, updatable = false)
    private Exam exam;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    /** Null with {@code oldAbsent} false: nothing had been entered. */
    @Column(name = "old_marks", precision = 6, scale = 2, updatable = false)
    private BigDecimal oldMarks;

    @Column(name = "old_absent", nullable = false, updatable = false)
    private boolean oldAbsent;

    @Column(name = "new_marks", nullable = false, precision = 6, scale = 2, updatable = false)
    private BigDecimal newMarks;

    @Column(name = "reason", nullable = false, length = 500, updatable = false)
    private String reason;

    @Column(name = "corrected_by", nullable = false, updatable = false)
    private Long correctedBy;

    @Column(name = "corrected_at", nullable = false, updatable = false)
    private Instant correctedAt;

    protected MarkCorrection() {
    }

    public MarkCorrection(ExamResult examResult, BigDecimal oldMarks, boolean oldAbsent, BigDecimal newMarks,
                          String reason, Long correctedBy, Instant correctedAt) {
        this.examResult = examResult;
        this.exam = examResult.getExamSchedule().getExam();
        this.student = examResult.getStudent();
        this.oldMarks = oldMarks;
        this.oldAbsent = oldAbsent;
        this.newMarks = newMarks;
        this.reason = reason;
        this.correctedBy = correctedBy;
        this.correctedAt = correctedAt;
    }

    public UUID getUuid() {
        return uuid;
    }

    public ExamResult getExamResult() {
        return examResult;
    }

    public BigDecimal getOldMarks() {
        return oldMarks;
    }

    public boolean isOldAbsent() {
        return oldAbsent;
    }

    public BigDecimal getNewMarks() {
        return newMarks;
    }

    public String getReason() {
        return reason;
    }

    public Long getCorrectedBy() {
        return correctedBy;
    }

    public Instant getCorrectedAt() {
        return correctedAt;
    }
}
