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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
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

    /** An optional resume (V88): the stored file's key, its name as uploaded, its type and size. */
    @Column(name = "resume_key", length = 300)
    private String resumeKey;

    @Column(name = "resume_name", length = 200)
    private String resumeName;

    @Column(name = "resume_type", length = 100)
    private String resumeType;

    @Column(name = "resume_size")
    private Integer resumeSize;

    /** Typed in by the school, or sent through the apply link (V88). */
    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12, updatable = false)
    private CandidateSource source = CandidateSource.OFFICE;

    @Column(name = "qualification", length = 200)
    private String qualification;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "experience_years")
    private Integer experienceYears;

    /** DPDP Act, 2023 (V88): when and how the candidate agreed to the school's notice, and which notice. */
    @Column(name = "consent_at", updatable = false)
    private Instant consentAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "consent_how", length = 12, updatable = false)
    private ConsentHow consentHow;

    @Column(name = "consent_notice", length = 30, updatable = false)
    private String consentNotice;

    /** Optional (V89): agreed to be kept on file for future openings; when. Withdrawn by unticking. */
    @Column(name = "keep_on_file", nullable = false)
    private boolean keepOnFile;

    @Column(name = "keep_on_file_at")
    private Instant keepOnFileAt;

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

    /** Optional details, as the candidate gives them. */
    public void background(String qualification, Integer experienceYears) {
        this.qualification = qualification;
        this.experienceYears = experienceYears;
    }

    /** Recorded once, when the candidate is added; never changed afterwards. */
    public void consented(CandidateSource source, ConsentHow how, String notice, Instant at) {
        this.source = source;
        this.consentHow = how;
        this.consentNotice = notice;
        this.consentAt = at;
    }

    /** Returns the key of the file it replaces, or null. */
    public String attachResume(String key, String name, String type, int size) {
        String old = resumeKey;
        this.resumeKey = key;
        this.resumeName = name;
        this.resumeType = type;
        this.resumeSize = size;
        return old;
    }

    /** Returns the key of the file removed, or null. */
    public String removeResume() {
        String old = resumeKey;
        this.resumeKey = null;
        this.resumeName = null;
        this.resumeType = null;
        this.resumeSize = null;
        return old;
    }

    /** Given or withdrawn; the time is kept only while it stands. */
    public void keepOnFile(boolean keep, Instant at) {
        if (keep == keepOnFile) {
            return;
        }
        this.keepOnFile = keep;
        this.keepOnFileAt = keep ? at : null;
    }

    public boolean isKeepOnFile() {
        return keepOnFile;
    }

    public Instant getKeepOnFileAt() {
        return keepOnFileAt;
    }

    public String getResumeKey() {
        return resumeKey;
    }

    public String getResumeName() {
        return resumeName;
    }

    public String getResumeType() {
        return resumeType;
    }

    public Integer getResumeSize() {
        return resumeSize;
    }

    public CandidateSource getSource() {
        return source;
    }

    public String getQualification() {
        return qualification;
    }

    public Integer getExperienceYears() {
        return experienceYears;
    }

    public Instant getConsentAt() {
        return consentAt;
    }

    public ConsentHow getConsentHow() {
        return consentHow;
    }

    public String getConsentNotice() {
        return consentNotice;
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
