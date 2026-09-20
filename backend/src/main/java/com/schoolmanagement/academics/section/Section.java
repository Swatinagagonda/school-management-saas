package com.schoolmanagement.academics.section;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A division within a class: "A", "B", "Blue".
 *
 * <p>The unit almost everything operational works against. Attendance is taken
 * per section, the timetable is a grid of section by period, and a teacher is
 * assigned to a section rather than to a whole grade.
 */
@Entity
@Table(name = "sections")
public class Section extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    /**
     * EAGER, and correct here: a section is meaningless without knowing which
     * class it belongs to, so every screen that loads one shows both. Lazy
     * loading would guarantee a second query every time.
     */
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private SchoolClass schoolClass;

    @Column(name = "name", nullable = false, length = 30)
    private String name;

    /** NULL means no limit, rather than a sentinel that would reject everyone. */
    @Column(name = "capacity")
    private Integer capacity;

    /**
     * LAZY: most screens listing sections do not show the class teacher, and
     * a list of 30 sections would otherwise join staff 30 times.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_teacher_id")
    private Staff classTeacher;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Section() {
        // Required by JPA.
    }

    public Section(SchoolClass schoolClass, String name, Integer capacity) {
        this.schoolClass = schoolClass;
        this.name = name;
        this.capacity = capacity;
    }

    /** "Grade 5 - A", as it appears throughout the product. */
    public String displayName() {
        return schoolClass.getName() + " - " + name;
    }

    public boolean hasCapacityLimit() {
        return capacity != null;
    }

    /**
     * Whether another student fits.
     *
     * <p>Takes the current occupancy rather than holding it, because the count
     * changes under the caller's feet and only the service knows the session.
     */
    public boolean canAccept(long currentOccupancy) {
        return !hasCapacityLimit() || currentOccupancy < capacity;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void markDeleted() {
        if (deletedAt == null) {
            deletedAt = Instant.now();
        }
    }

    public UUID getUuid() {
        return uuid;
    }

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public Staff getClassTeacher() {
        return classTeacher;
    }

    public void setClassTeacher(Staff classTeacher) {
        this.classTeacher = classTeacher;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
