package com.schoolmanagement.people.assignment;

import com.schoolmanagement.academics.section.Section;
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

import java.util.UUID;

/**
 * Who teaches which subject, in which section, for a session.
 *
 * <p><strong>This is an authorisation input, not just a timetable aid.</strong>
 * Phase 9 reads it to decide which registers a teacher may mark, and Phase 11
 * to decide whose marks they may enter. A wrong row here is a teacher editing
 * another class's records, so the rules around it are enforced in the service
 * and backed by unique indexes.
 */
@Entity
@Table(name = "teacher_assignments")
public class TeacherAssignment extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "staff_id", nullable = false, updatable = false)
    private Staff staff;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "section_id", nullable = false, updatable = false)
    private Section section;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "subject_id", nullable = false, updatable = false)
    private Subject subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    protected TeacherAssignment() {
        // Required by JPA.
    }

    public TeacherAssignment(Staff staff, Section section, Subject subject,
                             AcademicSession session) {
        this.staff = staff;
        this.section = section;
        this.subject = subject;
        this.session = session;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Staff getStaff() {
        return staff;
    }

    public Section getSection() {
        return section;
    }

    public Subject getSubject() {
        return subject;
    }

    public AcademicSession getSession() {
        return session;
    }
}
