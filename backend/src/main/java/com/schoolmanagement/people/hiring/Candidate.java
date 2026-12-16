package com.schoolmanagement.people.hiring;

import com.schoolmanagement.people.staff.Staff;
import com.schoolmanagement.people.staff.StaffType;
import com.schoolmanagement.platform.campus.Campus;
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
 * Someone applying for a post at the school (owner, 2026-12-15, step H1). Never an Aadhaar number. Which stage may
 * follow which is {@link HiringStage}'s; the service checks it.
 */
@Entity
@Table(name = "hiring_candidates")
public class Candidate extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    @Column(name = "first_name", nullable = false, length = 80)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 80)
    private String lastName;

    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "applied_for", nullable = false, length = 100)
    private String appliedFor;

    @Enumerated(EnumType.STRING)
    @Column(name = "staff_type", nullable = false, length = 20)
    private StaffType staffType;

    @Column(name = "applied_on", nullable = false)
    private LocalDate appliedOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false, length = 15)
    private HiringStage stage = HiringStage.APPLIED;

    @Column(name = "stage_on", nullable = false)
    private LocalDate stageOn;

    @Column(name = "notes", length = 2000)
    private String notes;

    /** The staff record made when the candidate joined (V84); there exactly when Joined. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id")
    private Staff staff;

    /** A month's pay offered (V83); seen and set only with hiring:pay. */
    @Column(name = "offered_pay", precision = 12, scale = 2)
    private BigDecimal offeredPay;

    protected Candidate() {
    }

    public Candidate(LocalDate appliedOn) {
        this.appliedOn = appliedOn;
        this.stageOn = appliedOn;
    }

    /** The details as typed; the stage is changed only through {@link #moveTo}. */
    public void describe(String firstName, String lastName, String phone, String email, String appliedFor,
                         StaffType staffType, LocalDate appliedOn, String notes) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.phone = phone;
        this.email = email;
        this.appliedFor = appliedFor;
        this.staffType = staffType;
        this.appliedOn = appliedOn;
        this.notes = notes;
        if (stageOn == null || stageOn.isBefore(appliedOn)) {
            stageOn = appliedOn;
        }
    }

    public void moveTo(HiringStage to, LocalDate on) {
        this.stage = to;
        this.stageOn = on.isBefore(appliedOn) ? appliedOn : on;
    }

    /** Joined: linked to the staff record made from them, in the same step (H3). */
    public void joined(Staff made, LocalDate on) {
        this.staff = made;
        moveTo(HiringStage.JOINED, on);
    }

    public Staff getStaff() {
        return staff;
    }

    public void setOfferedPay(BigDecimal offeredPay) {
        this.offeredPay = offeredPay;
    }

    public BigDecimal getOfferedPay() {
        return offeredPay;
    }

    public void setCampus(Campus campus) {
        this.campus = campus;
    }

    public String fullName() {
        return firstName + " " + lastName;
    }

    public UUID getUuid() {
        return uuid;
    }

    public Campus getCampus() {
        return campus;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getAppliedFor() {
        return appliedFor;
    }

    public StaffType getStaffType() {
        return staffType;
    }

    public LocalDate getAppliedOn() {
        return appliedOn;
    }

    public HiringStage getStage() {
        return stage;
    }

    public LocalDate getStageOn() {
        return stageOn;
    }

    public String getNotes() {
        return notes;
    }
}
