package com.schoolmanagement.attendance;

import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.people.student.Student;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One student's attendance for one day.
 *
 * <p>A unique constraint on (school, student, date) guarantees a single row
 * per student per day, which is what makes re-submitting a register safe
 * (ATT-3/ATT-4). Note the constraint is scoped to the student and date and
 * <em>not</em> the section: a student has one attendance state per day, and
 * including the section would let a mid-year transfer produce two
 * contradictory rows for the same morning.
 *
 * <p>The section is stored on the row rather than resolved through the
 * enrolment. That keeps February's register pointing at February's section
 * after a March transfer -- resolving it live would silently rewrite history.
 */
@Entity
@Table(name = "attendance_records")
public class AttendanceRecord extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    /**
     * EAGER: every read of this entity is a register or a student history, and
     * both show the student's name. Lazy would mean a query per row.
     */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "section_id", nullable = false)
    private Section section;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @Column(name = "attendance_date", nullable = false, updatable = false)
    private LocalDate attendanceDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private AttendanceStatus status;

    @Column(name = "remarks", length = 255)
    private String remarks;

    /**
     * The user who last marked this row.
     *
     * <p>A plain id rather than a {@code @ManyToOne}: nothing here ever needs
     * to navigate to the user, and a mapping would invite a lazy load on every
     * register row. "Who marked my child absent?" is answered by a deliberate
     * join when someone asks, not by every read.
     */
    @Column(name = "marked_by")
    private Long markedBy;

    @Column(name = "marked_at", nullable = false)
    private Instant markedAt;

    protected AttendanceRecord() {
        // Required by JPA.
    }

    public AttendanceRecord(Student student, Section section, AcademicSession session,
                            LocalDate attendanceDate, AttendanceStatus status) {
        this.student = student;
        this.section = section;
        this.session = session;
        this.attendanceDate = attendanceDate;
        this.status = status;
        this.markedAt = Instant.now();
    }

    /**
     * Applies a re-submission to an existing row (ATT-3).
     *
     * <p>The section is updated too: a student transferred earlier today
     * should have today's row attributed to the section that actually marked
     * it, not the one they left.
     */
    public void remark(AttendanceStatus newStatus, String newRemarks, Section markingSection,
                       Long markedByUserId) {
        this.status = newStatus;
        this.remarks = newRemarks;
        this.section = markingSection;
        this.markedBy = markedByUserId;
        this.markedAt = Instant.now();
    }

    public UUID getUuid() {
        return uuid;
    }

    public Student getStudent() {
        return student;
    }

    public Section getSection() {
        return section;
    }

    public AcademicSession getSession() {
        return session;
    }

    public LocalDate getAttendanceDate() {
        return attendanceDate;
    }

    public AttendanceStatus getStatus() {
        return status;
    }

    public void setStatus(AttendanceStatus status) {
        this.status = status;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
    }

    public Long getMarkedBy() {
        return markedBy;
    }

    public void setMarkedBy(Long markedBy) {
        this.markedBy = markedBy;
    }

    public Instant getMarkedAt() {
        return markedAt;
    }
}
