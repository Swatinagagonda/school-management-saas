package com.schoolmanagement.people.enrollment;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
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

import java.time.LocalDate;
import java.util.UUID;

/**
 * Places a student in a section for an academic session.
 *
 * <p>The single answer to "which class is this child in?". Attendance, fees
 * and results all resolve through this row, and a unique constraint on
 * (school, student, session) guarantees exactly one answer per year.
 *
 * <p>Deliberately holds {@code class} as well as {@code section}, even though
 * a section knows its class. Denormalised on purpose: "how many students in
 * Grade 5?" is a common question and answering it through a join to sections
 * on every attendance and fee query is wasted work.
 */
@Entity
@Table(name = "enrollments")
public class Enrollment extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "class_id", nullable = false)
    private SchoolClass schoolClass;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "section_id", nullable = false)
    private Section section;

    /** Unique within a section for a session, when set at all. */
    @Column(name = "roll_number", length = 20)
    private String rollNumber;

    @Column(name = "enrolled_on", nullable = false)
    private LocalDate enrolledOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EnrollmentStatus status = EnrollmentStatus.ENROLLED;

    protected Enrollment() {
        // Required by JPA.
    }

    public Enrollment(Student student, AcademicSession session, Section section,
                      LocalDate enrolledOn) {
        this.student = student;
        this.session = session;
        this.section = section;
        this.schoolClass = section.getSchoolClass();
        this.enrolledOn = enrolledOn;
    }

    /**
     * Moves this enrolment to a different section.
     *
     * <p>The class is updated too, so the denormalised column cannot drift out
     * of step with the section it was copied from.
     */
    public void moveTo(Section newSection) {
        this.section = newSection;
        this.schoolClass = newSection.getSchoolClass();
    }

    public boolean occupiesSeat() {
        return status.occupiesSeat();
    }

    public UUID getUuid() {
        return uuid;
    }

    public Student getStudent() {
        return student;
    }

    public AcademicSession getSession() {
        return session;
    }

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }

    public Section getSection() {
        return section;
    }

    public String getRollNumber() {
        return rollNumber;
    }

    public void setRollNumber(String rollNumber) {
        this.rollNumber = rollNumber;
    }

    public LocalDate getEnrolledOn() {
        return enrolledOn;
    }

    public EnrollmentStatus getStatus() {
        return status;
    }

    public void setStatus(EnrollmentStatus status) {
        this.status = status;
    }
}
