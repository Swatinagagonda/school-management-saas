package com.schoolmanagement.academics.subject;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.platform.session.AcademicSession;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Which subjects a class studies in a given session, and on what marks.
 *
 * <p>A join table with attributes: max and passing marks belong to the
 * pairing, not to the subject. Mathematics may be out of 100 in Grade 10 and
 * out of 50 in Grade 1.
 *
 * <p>Scoped to a session because a curriculum changes between years, and last
 * year's results must keep meaning what they meant then.
 */
@Entity
@Table(name = "class_subjects")
public class ClassSubject extends TenantAware {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private SchoolClass schoolClass;

    /** EAGER: this row exists to describe a subject, so it is always needed. */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "subject_id", nullable = false, updatable = false)
    private Subject subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @Column(name = "max_marks", nullable = false)
    private int maxMarks = 100;

    @Column(name = "passing_marks", nullable = false)
    private int passingMarks = 33;

    @Column(name = "is_elective", nullable = false)
    private boolean elective;

    protected ClassSubject() {
        // Required by JPA.
    }

    public ClassSubject(SchoolClass schoolClass, Subject subject, AcademicSession session) {
        this.schoolClass = schoolClass;
        this.subject = subject;
        this.session = session;
    }

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }

    public Subject getSubject() {
        return subject;
    }

    public AcademicSession getSession() {
        return session;
    }

    public int getMaxMarks() {
        return maxMarks;
    }

    public void setMaxMarks(int maxMarks) {
        this.maxMarks = maxMarks;
    }

    public int getPassingMarks() {
        return passingMarks;
    }

    public void setPassingMarks(int passingMarks) {
        this.passingMarks = passingMarks;
    }

    public boolean isElective() {
        return elective;
    }

    public void setElective(boolean elective) {
        this.elective = elective;
    }
}
