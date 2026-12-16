package com.schoolmanagement.people.hiring;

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
import java.time.LocalDate;
import java.util.UUID;

/**
 * A hiring letter as issued (owner, 2026-12-16, step H2): its serial, date and issuer, and what was printed, so a
 * reprint is the same letter. Never changed after it is issued; a new version is a new letter with a new serial.
 */
@Entity
@Table(name = "hiring_letters")
public class HiringLetter extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_id", updatable = false)
    private Candidate candidate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id")
    private Staff staff;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 12, updatable = false)
    private LetterKind kind;

    @Column(name = "serial", nullable = false, length = 30, updatable = false)
    private String serial;

    @Column(name = "issued_on", nullable = false, updatable = false)
    private LocalDate issuedOn;

    @Column(name = "issued_by", nullable = false, length = 150, updatable = false)
    private String issuedBy;

    @Column(name = "person_name", nullable = false, length = 170, updatable = false)
    private String personName;

    @Column(name = "post", nullable = false, length = 100, updatable = false)
    private String post;

    @Column(name = "joining_on", updatable = false)
    private LocalDate joiningOn;

    /** The last working day printed on an experience certificate (V85); empty for someone still working here. */
    @Column(name = "left_on", updatable = false)
    private LocalDate leftOn;

    @Column(name = "pay", precision = 12, scale = 2, updatable = false)
    private BigDecimal pay;

    @Column(name = "reporting_to", length = 150, updatable = false)
    private String reportingTo;

    @Column(name = "probation", length = 100, updatable = false)
    private String probation;

    @Column(name = "working_hours", length = 100, updatable = false)
    private String workingHours;

    @Column(name = "note", length = 500, updatable = false)
    private String note;

    protected HiringLetter() {
    }

    /** An offer letter for a candidate, with what it prints. */
    public static HiringLetter offer(Candidate candidate, String serial, LocalDate issuedOn, String issuedBy,
                                     LocalDate joiningOn, BigDecimal pay, String reportingTo, String probation,
                                     String workingHours, String note) {
        HiringLetter l = new HiringLetter();
        l.candidate = candidate;
        l.kind = LetterKind.OFFER;
        l.serial = serial;
        l.issuedOn = issuedOn;
        l.issuedBy = issuedBy;
        l.personName = candidate.fullName();
        l.post = candidate.getAppliedFor();
        l.joiningOn = joiningOn;
        l.pay = pay;
        l.reportingTo = reportingTo;
        l.probation = probation;
        l.workingHours = workingHours;
        l.note = note;
        return l;
    }

    /** A joining letter for a staff member (and the candidate they joined from, if any), with what it prints. */
    public static HiringLetter joining(Staff staff, Candidate candidate, String serial, LocalDate issuedOn, String issuedBy,
                                       String reportingTo, String workingHours, String note) {
        HiringLetter l = new HiringLetter();
        l.staff = staff;
        l.candidate = candidate;
        l.kind = LetterKind.JOINING;
        l.serial = serial;
        l.issuedOn = issuedOn;
        l.issuedBy = issuedBy;
        l.personName = staff.fullName();
        l.post = staff.getDesignation();
        l.joiningOn = staff.getJoiningDate();
        l.reportingTo = reportingTo;
        l.workingHours = workingHours;
        l.note = note;
        return l;
    }

    /**
     * An experience certificate from the staff record as it is now (step H5): the dates are the record's, never typed;
     * {@code leftOn} empty for someone still working here.
     */
    public static HiringLetter experience(Staff staff, Candidate candidate, String serial, LocalDate issuedOn,
                                          String issuedBy, String note) {
        HiringLetter l = new HiringLetter();
        l.staff = staff;
        l.candidate = candidate;
        l.kind = LetterKind.EXPERIENCE;
        l.serial = serial;
        l.issuedOn = issuedOn;
        l.issuedBy = issuedBy;
        l.personName = staff.fullName();
        l.post = staff.getDesignation();
        l.joiningOn = staff.getJoiningDate();
        l.leftOn = staff.getLeftOn();
        l.note = note;
        return l;
    }

    public LocalDate getLeftOn() {
        return leftOn;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Candidate getCandidate() {
        return candidate;
    }

    public Staff getStaff() {
        return staff;
    }

    public LetterKind getKind() {
        return kind;
    }

    public String getSerial() {
        return serial;
    }

    public LocalDate getIssuedOn() {
        return issuedOn;
    }

    public String getIssuedBy() {
        return issuedBy;
    }

    public String getPersonName() {
        return personName;
    }

    public String getPost() {
        return post;
    }

    public LocalDate getJoiningOn() {
        return joiningOn;
    }

    public BigDecimal getPay() {
        return pay;
    }

    public String getReportingTo() {
        return reportingTo;
    }

    public String getProbation() {
        return probation;
    }

    public String getWorkingHours() {
        return workingHours;
    }

    public String getNote() {
        return note;
    }
}
