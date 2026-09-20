package com.schoolmanagement.exams;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.subject.Subject;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * One paper: this exam, this class, this subject (EXM-2).
 *
 * <p>{@code maxMarks} lives here rather than on {@code class_subjects} because
 * an exam can be out of 50 while the curriculum's nominal total is 100. The
 * paper decides what it is marked out of.
 */
@Entity
@Table(name = "exam_schedules")
public class ExamSchedule extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "exam_id", nullable = false, updatable = false)
    private Exam exam;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "subject_id", nullable = false, updatable = false)
    private Subject subject;

    @Column(name = "exam_date", nullable = false)
    private LocalDate examDate;

    @Column(name = "start_time")
    private LocalTime startTime;

    @Column(name = "end_time")
    private LocalTime endTime;

    @Column(name = "max_marks", nullable = false, precision = 6, scale = 2)
    private BigDecimal maxMarks;

    @Column(name = "passing_marks", nullable = false, precision = 6, scale = 2)
    private BigDecimal passingMarks;

    @Column(name = "room", length = 60)
    private String room;

    protected ExamSchedule() {
        // Required by JPA.
    }

    public ExamSchedule(Exam exam, SchoolClass schoolClass, Subject subject,
                        LocalDate examDate, BigDecimal maxMarks, BigDecimal passingMarks) {
        this.exam = exam;
        this.schoolClass = schoolClass;
        this.subject = subject;
        this.examDate = examDate;
        this.maxMarks = maxMarks;
        this.passingMarks = passingMarks;
    }

    /** Whether a mark is within 0..maxMarks. The upper bound no CHECK can reach. */
    public boolean accepts(BigDecimal marks) {
        return marks != null
                && marks.signum() >= 0
                && marks.compareTo(maxMarks) <= 0;
    }

    public boolean isPass(BigDecimal marks) {
        return marks != null && marks.compareTo(passingMarks) >= 0;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Exam getExam() {
        return exam;
    }

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }

    public Subject getSubject() {
        return subject;
    }

    public LocalDate getExamDate() {
        return examDate;
    }

    public void setExamDate(LocalDate examDate) {
        this.examDate = examDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public BigDecimal getMaxMarks() {
        return maxMarks;
    }

    public void setMaxMarks(BigDecimal maxMarks) {
        this.maxMarks = maxMarks;
    }

    public BigDecimal getPassingMarks() {
        return passingMarks;
    }

    public void setPassingMarks(BigDecimal passingMarks) {
        this.passingMarks = passingMarks;
    }

    public String getRoom() {
        return room;
    }

    public void setRoom(String room) {
        this.room = room;
    }
}
