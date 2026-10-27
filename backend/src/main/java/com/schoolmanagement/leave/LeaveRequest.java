package com.schoolmanagement.leave;

import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Someone asking for days off, and what was decided.
 *
 * <p>Step A holds staff leave; the student columns of {@code leave_requests}
 * are for Step B. The days asked for are counted once, when asked, so every
 * screen shows the same number. The service checks what may change when.
 */
@Entity
@Table(name = "leave_requests")
public class LeaveRequest extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10, updatable = false)
    private LeaveKind kind;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "staff_id", updatable = false)
    private Staff staff;

    @Enumerated(EnumType.STRING)
    @Column(name = "leave_type", nullable = false, length = 10, updatable = false)
    private LeaveType leaveType;

    @Column(name = "from_date", nullable = false, updatable = false)
    private LocalDate fromDate;

    @Column(name = "to_date", nullable = false, updatable = false)
    private LocalDate toDate;

    @Column(name = "half_day", nullable = false, updatable = false)
    private boolean halfDay;

    @Column(name = "days", nullable = false, precision = 5, scale = 1, updatable = false)
    private BigDecimal days;

    @Column(name = "reason", nullable = false, length = 500, updatable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private LeaveStatus status = LeaveStatus.REQUESTED;

    @Column(name = "requested_by", updatable = false)
    private Long requestedBy;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_note", length = 255)
    private String decisionNote;

    @Column(name = "cut_short_on")
    private LocalDate cutShortOn;

    protected LeaveRequest() {
        // Required by JPA.
    }

    /** A member of staff's own leave. */
    static LeaveRequest forStaff(Staff staff, LeaveType type, LocalDate from, LocalDate to, boolean halfDay,
                                 BigDecimal days, String reason, Long requestedBy) {
        LeaveRequest request = new LeaveRequest();
        request.kind = LeaveKind.STAFF;
        request.staff = staff;
        request.leaveType = type;
        request.fromDate = from;
        request.toDate = to;
        request.halfDay = halfDay;
        request.days = days;
        request.reason = reason;
        request.requestedBy = requestedBy;
        return request;
    }

    void approve(Long by, Instant at) {
        this.status = LeaveStatus.APPROVED;
        this.decidedBy = by;
        this.decidedAt = at;
    }

    void reject(Long by, Instant at, String note) {
        this.status = LeaveStatus.REJECTED;
        this.decidedBy = by;
        this.decidedAt = at;
        this.decisionNote = note;
    }

    /** Withdrawn while waiting, or approved leave called off before its first day. */
    void cancel() {
        this.status = LeaveStatus.CANCELLED;
    }

    /** Approved leave called off once under way: it ends on this day. */
    void cutShort(LocalDate lastDay) {
        this.cutShortOn = lastDay;
    }

    /** The last day that is still leave: the end date, or the day it was cut short. */
    public LocalDate lastDay() {
        return cutShortOn != null ? cutShortOn : toDate;
    }

    public UUID getUuid() {
        return uuid;
    }

    public LeaveKind getKind() {
        return kind;
    }

    public Staff getStaff() {
        return staff;
    }

    public LeaveType getLeaveType() {
        return leaveType;
    }

    public LocalDate getFromDate() {
        return fromDate;
    }

    public LocalDate getToDate() {
        return toDate;
    }

    public boolean isHalfDay() {
        return halfDay;
    }

    public BigDecimal getDays() {
        return days;
    }

    public String getReason() {
        return reason;
    }

    public LeaveStatus getStatus() {
        return status;
    }

    public Long getRequestedBy() {
        return requestedBy;
    }

    public Long getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public LocalDate getCutShortOn() {
        return cutShortOn;
    }
}
