package com.schoolmanagement.attendance.staff;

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
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One staff member's attendance for one day.
 *
 * <p>At most one per person per day ({@code uq_staff_attendance_day}), so two
 * scans at the gate, or a scan and a hand entry, update one row rather than
 * making two.
 */
@Entity
@Table(name = "staff_attendance")
public class StaffAttendance extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "staff_id", nullable = false, updatable = false)
    private Staff staff;

    @Column(name = "attendance_date", nullable = false, updatable = false)
    private LocalDate attendanceDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private StaffAttendanceStatus status;

    /** When the card was scanned; null for a day marked by hand. */
    @Column(name = "check_in_at")
    private Instant checkInAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 10)
    private AttendanceSource source;

    @Column(name = "marked_by")
    private Long markedBy;

    @Column(name = "remarks", length = 255)
    private String remarks;

    // Where the scan came from (V24); empty for a day marked by hand.

    @Column(name = "scan_address", length = 45)
    private String scanAddress;

    @Column(name = "scan_latitude", precision = 9, scale = 6)
    private BigDecimal scanLatitude;

    @Column(name = "scan_longitude", precision = 9, scale = 6)
    private BigDecimal scanLongitude;

    @Column(name = "scan_accuracy_m")
    private Integer scanAccuracyMeters;

    @Column(name = "scan_distance_m")
    private Integer scanDistanceMeters;

    @Enumerated(EnumType.STRING)
    @Column(name = "scan_check", length = 10)
    private SiteCheck.Via scanCheck;

    protected StaffAttendance() {
        // Required by JPA.
    }

    public StaffAttendance(Staff staff, LocalDate attendanceDate, StaffAttendanceStatus status,
                           AttendanceSource source, Long markedBy) {
        this.staff = staff;
        this.attendanceDate = attendanceDate;
        this.status = status;
        this.source = source;
        this.markedBy = markedBy;
    }

    /** A card scanned: at school, on time or late, at this instant, and where the scan came from. */
    public void checkIn(StaffAttendanceStatus arrival, Instant at, Long by, ScanOrigin origin) {
        this.status = arrival;
        this.checkInAt = at;
        this.source = AttendanceSource.QR;
        this.markedBy = by;
        this.scanAddress = origin.address() == null || origin.address().length() > 45 ? null : origin.address();
        this.scanLatitude = degrees(origin.latitude());
        this.scanLongitude = degrees(origin.longitude());
        this.scanAccuracyMeters = origin.accuracyMeters() == null
                ? null : (int) Math.min(Math.round(Math.max(origin.accuracyMeters(), 0)), Integer.MAX_VALUE);
        this.scanDistanceMeters = origin.distanceMeters();
        this.scanCheck = origin.via();
    }

    private static BigDecimal degrees(Double value) {
        return value == null ? null : BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP);
    }

    public String getScanAddress() {
        return scanAddress;
    }

    public BigDecimal getScanLatitude() {
        return scanLatitude;
    }

    public BigDecimal getScanLongitude() {
        return scanLongitude;
    }

    public Integer getScanAccuracyMeters() {
        return scanAccuracyMeters;
    }

    public Integer getScanDistanceMeters() {
        return scanDistanceMeters;
    }

    public SiteCheck.Via getScanCheck() {
        return scanCheck;
    }

    /** On approved leave: the day says so, and that it came from the request rather than by hand. */
    public void markLeave(String remarks, Long by) {
        this.status = StaffAttendanceStatus.LEAVE;
        this.source = AttendanceSource.LEAVE;
        this.remarks = remarks;
        this.markedBy = by;
    }

    /** Set by hand. A scanned check-in time is kept: it is still when they arrived. */
    public void mark(StaffAttendanceStatus status, String remarks, Long by) {
        this.status = status;
        this.remarks = remarks;
        this.markedBy = by;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Staff getStaff() {
        return staff;
    }

    public LocalDate getAttendanceDate() {
        return attendanceDate;
    }

    public StaffAttendanceStatus getStatus() {
        return status;
    }

    public Instant getCheckInAt() {
        return checkInAt;
    }

    public AttendanceSource getSource() {
        return source;
    }

    public Long getMarkedBy() {
        return markedBy;
    }

    public String getRemarks() {
        return remarks;
    }
}
