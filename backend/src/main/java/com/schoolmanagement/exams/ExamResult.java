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
 * One student's mark for one paper (EXM-3, EXM-4).
 *
 * <p><strong>Absent is not zero.</strong> {@code marksObtained} is null when
 * the student did not sit the paper, and a CHECK constraint makes the two
 * mutually exclusive. They are different facts about a child: a zero means
 * they sat it and scored nothing, and averaging an absence as zero would
 * quietly punish an illness.
 */
@Entity
@Table(name = "exam_results")
public class ExamResult extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "exam_schedule_id", nullable = false, updatable = false)
    private ExamSchedule examSchedule;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    /** Null when absent. */
    @Column(name = "marks_obtained", precision = 6, scale = 2)
    private BigDecimal marksObtained;

    @Column(name = "is_absent", nullable = false)
    private boolean absent = false;

    @Column(name = "remarks", length = 255)
    private String remarks;

    @Column(name = "entered_by")
    private Long enteredBy;

    @Column(name = "entered_at", nullable = false)
    private Instant enteredAt = Instant.now();

    protected ExamResult() {
        // Required by JPA.
    }

    public ExamResult(ExamSchedule examSchedule, Student student) {
        this.examSchedule = examSchedule;
        this.student = student;
    }

    /** Records a mark, clearing any previous absence. */
    public void award(BigDecimal marks, String newRemarks, Long userId) {
        this.marksObtained = marks;
        this.absent = false;
        this.remarks = newRemarks;
        this.enteredBy = userId;
        this.enteredAt = Instant.now();
    }

    /** Records an absence, clearing any previous mark. */
    public void markAbsent(String newRemarks, Long userId) {
        this.marksObtained = null;
        this.absent = true;
        this.remarks = newRemarks;
        this.enteredBy = userId;
        this.enteredAt = Instant.now();
    }

    /** Whether this result counts towards a total. An absence does not. */
    public boolean counts() {
        return !absent && marksObtained != null;
    }

    public boolean isPass() {
        return counts() && examSchedule.isPass(marksObtained);
    }

    public UUID getUuid() {
        return uuid;
    }

    public ExamSchedule getExamSchedule() {
        return examSchedule;
    }

    public Student getStudent() {
        return student;
    }

    public BigDecimal getMarksObtained() {
        return marksObtained;
    }

    public boolean isAbsent() {
        return absent;
    }

    public String getRemarks() {
        return remarks;
    }

    public Long getEnteredBy() {
        return enteredBy;
    }

    public Instant getEnteredAt() {
        return enteredAt;
    }
}
