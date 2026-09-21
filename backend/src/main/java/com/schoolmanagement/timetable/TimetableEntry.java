package com.schoolmanagement.timetable;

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

import java.time.DayOfWeek;
import java.util.UUID;

/**
 * One cell of the weekly grid: this section, this weekday, this period (TTB-2).
 *
 * <p>The entity is deliberately thin. The rule that matters here -- a teacher
 * cannot be in two places at once -- is not enforced in this class or in the
 * service, but by {@code uq_teacher_slot} in the database, because it is a
 * concurrency rule and only the database sees every writer at once.
 */
@Entity
@Table(name = "timetable_entries")
public class TimetableEntry extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AcademicSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "section_id", nullable = false, updatable = false)
    private Section section;

    /** ISO-8601, matching {@link DayOfWeek#getValue()}: 1 = Monday. */
    @Column(name = "day_of_week", nullable = false)
    private short dayOfWeek;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "period_slot_id", nullable = false)
    private PeriodSlot periodSlot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    /**
     * Null while the subject is scheduled but unstaffed.
     *
     * <p>A real intermediate state: schools routinely lay out the week before
     * deciding who takes what. It is also what makes {@code uq_teacher_slot}
     * a partial index -- any number of unstaffed periods may share a slot.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id")
    private Staff staff;

    @Column(name = "room", length = 60)
    private String room;

    protected TimetableEntry() {
        // Required by JPA.
    }

    public TimetableEntry(AcademicSession session, Section section, DayOfWeek dayOfWeek,
                          PeriodSlot periodSlot, Subject subject) {
        this.session = session;
        this.section = section;
        this.dayOfWeek = (short) dayOfWeek.getValue();
        this.periodSlot = periodSlot;
        this.subject = subject;
    }

    public DayOfWeek day() {
        return DayOfWeek.of(dayOfWeek);
    }

    public boolean isStaffed() {
        return staff != null;
    }

    public UUID getUuid() {
        return uuid;
    }

    public AcademicSession getSession() {
        return session;
    }

    public Section getSection() {
        return section;
    }

    public short getDayOfWeek() {
        return dayOfWeek;
    }

    public void setDayOfWeek(DayOfWeek dayOfWeek) {
        this.dayOfWeek = (short) dayOfWeek.getValue();
    }

    public PeriodSlot getPeriodSlot() {
        return periodSlot;
    }

    public void setPeriodSlot(PeriodSlot periodSlot) {
        this.periodSlot = periodSlot;
    }

    public Subject getSubject() {
        return subject;
    }

    public void setSubject(Subject subject) {
        this.subject = subject;
    }

    public Staff getStaff() {
        return staff;
    }

    public void setStaff(Staff staff) {
        this.staff = staff;
    }

    public String getRoom() {
        return room;
    }

    public void setRoom(String room) {
        this.room = room;
    }
}
