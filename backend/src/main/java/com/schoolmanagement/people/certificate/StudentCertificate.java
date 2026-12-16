package com.schoolmanagement.people.certificate;

import com.schoolmanagement.people.student.Student;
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
 * A certificate issued to a student (owner, 2026-12-13, V81): its award, serial number, date and issuer, and the
 * name and class as printed, so a reprint is the same certificate. Cancelled with a reason, never deleted: the serial
 * stays used.
 */
@Entity
@Table(name = "student_certificates")
public class StudentCertificate extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 30, updatable = false)
    private CertificateKind kind;

    @Column(name = "title", nullable = false, length = 120, updatable = false)
    private String title;

    @Column(name = "reason", length = 300, updatable = false)
    private String reason;

    @Column(name = "period_from", updatable = false)
    private LocalDate periodFrom;

    @Column(name = "period_to", updatable = false)
    private LocalDate periodTo;

    @Column(name = "student_name", nullable = false, length = 200, updatable = false)
    private String studentName;

    @Column(name = "class_name", length = 120, updatable = false)
    private String className;

    @Column(name = "serial", nullable = false, length = 30, updatable = false)
    private String serial;

    @Column(name = "issued_on", nullable = false, updatable = false)
    private LocalDate issuedOn;

    @Column(name = "issued_by", nullable = false, length = 150, updatable = false)
    private String issuedBy;

    @Column(name = "cancelled_on")
    private LocalDate cancelledOn;

    @Column(name = "cancelled_by", length = 150)
    private String cancelledBy;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    protected StudentCertificate() {
    }

    public StudentCertificate(Student student, CertificateKind kind, String title, String reason, LocalDate periodFrom,
                              LocalDate periodTo, String studentName, String className, String serial,
                              LocalDate issuedOn, String issuedBy) {
        this.student = student;
        this.kind = kind;
        this.title = title;
        this.reason = reason;
        this.periodFrom = periodFrom;
        this.periodTo = periodTo;
        this.studentName = studentName;
        this.className = className;
        this.serial = serial;
        this.issuedOn = issuedOn;
        this.issuedBy = issuedBy;
    }

    public void cancel(LocalDate on, String by, String why) {
        this.cancelledOn = on;
        this.cancelledBy = by;
        this.cancelReason = why;
    }

    public boolean isCancelled() {
        return cancelledOn != null;
    }

    public UUID getUuid() { return uuid; }
    public Student getStudent() { return student; }
    public CertificateKind getKind() { return kind; }
    public String getTitle() { return title; }
    public String getReason() { return reason; }
    public LocalDate getPeriodFrom() { return periodFrom; }
    public LocalDate getPeriodTo() { return periodTo; }
    public String getStudentName() { return studentName; }
    public String getClassName() { return className; }
    public String getSerial() { return serial; }
    public LocalDate getIssuedOn() { return issuedOn; }
    public String getIssuedBy() { return issuedBy; }
    public LocalDate getCancelledOn() { return cancelledOn; }
    public String getCancelledBy() { return cancelledBy; }
    public String getCancelReason() { return cancelReason; }
}
