package com.schoolmanagement.timetable;

import com.schoolmanagement.platform.campus.Campus;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalTime;
import java.util.UUID;

/**
 * One row of the bell schedule (TTB-1).
 *
 * <p>Period 1 is 08:00-08:40, period 2 is 08:45-09:25, and morning break is a
 * slot of its own. Modelling breaks as slots rather than as gaps is what lets
 * a grid distinguish "break" from "nothing scheduled yet" -- two very
 * different things to the person reading it.
 */
@Entity
@Table(name = "period_slots")
public class PeriodSlot extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    /**
     * Null means the schedule applies to the whole school.
     *
     * <p>A single-campus school never has to think about campuses. A
     * multi-campus one can give a second site its own bell times when its
     * buses arrive later.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    @Column(name = "period_number", nullable = false)
    private short periodNumber;

    /** "Morning break", "Assembly". Null falls back to "Period N". */
    @Column(name = "label", length = 40)
    private String label;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "is_break", nullable = false)
    private boolean breakSlot;

    protected PeriodSlot() {
        // Required by JPA.
    }

    public PeriodSlot(short periodNumber, LocalTime startTime, LocalTime endTime) {
        this.periodNumber = periodNumber;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    /** What the grid header shows. */
    public String displayName() {
        if (label != null && !label.isBlank()) {
            return label;
        }
        return breakSlot ? "Break" : "Period " + periodNumber;
    }

    /**
     * Whether this slot's time range overlaps another's.
     *
     * <p>Touching ends do not overlap: a period ending at 08:40 and the next
     * starting at 08:40 is a normal bell schedule, not a clash.
     */
    public boolean overlaps(LocalTime otherStart, LocalTime otherEnd) {
        return startTime.isBefore(otherEnd) && otherStart.isBefore(endTime);
    }

    public UUID getUuid() {
        return uuid;
    }

    public Campus getCampus() {
        return campus;
    }

    public void setCampus(Campus campus) {
        this.campus = campus;
    }

    public short getPeriodNumber() {
        return periodNumber;
    }

    public void setPeriodNumber(short periodNumber) {
        this.periodNumber = periodNumber;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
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

    public boolean isBreakSlot() {
        return breakSlot;
    }

    public void setBreakSlot(boolean breakSlot) {
        this.breakSlot = breakSlot;
    }
}
