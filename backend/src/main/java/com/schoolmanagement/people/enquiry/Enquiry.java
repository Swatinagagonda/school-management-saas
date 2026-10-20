package com.schoolmanagement.people.enquiry;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.people.guardian.Relationship;
import com.schoolmanagement.people.student.Gender;
import com.schoolmanagement.people.student.Student;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/**
 * A family asking about a place, followed by the office until the child is
 * admitted or the enquiry is closed.
 *
 * <p>The status methods enforce only what must always hold of one row;
 * which change is allowed from where is decided in {@link EnquiryService}.
 */
@Entity
@Table(name = "admission_enquiries")
public class Enquiry extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "enquiry_number", nullable = false, length = 30, updatable = false)
    private String enquiryNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private EnquiryStatus status = EnquiryStatus.NEW;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 15)
    private EnquirySource source;

    @Column(name = "child_first_name", nullable = false, length = 80)
    private String childFirstName;

    @Column(name = "child_last_name", nullable = false, length = 80)
    private String childLastName;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", length = 10)
    private Gender gender;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id")
    private SchoolClass schoolClass;

    @Column(name = "parent_first_name", nullable = false, length = 80)
    private String parentFirstName;

    @Column(name = "parent_last_name", nullable = false, length = 80)
    private String parentLastName;

    @Enumerated(EnumType.STRING)
    @Column(name = "relationship", nullable = false, length = 20)
    private Relationship relationship;

    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "notes", length = 2000)
    private String notes;

    @Column(name = "visit_on")
    private LocalDate visitOn;

    @Column(name = "visit_time")
    private LocalTime visitTime;

    @Column(name = "closed_reason", length = 255)
    private String closedReason;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    @Column(name = "status_changed_at", nullable = false)
    private Instant statusChangedAt = Instant.now();

    protected Enquiry() {
        // JPA
    }

    public Enquiry(String enquiryNumber, EnquirySource source) {
        this.enquiryNumber = enquiryNumber;
        this.source = source;
    }

    // ------------------------------------------------------------- details

    public void describeChild(String firstName, String lastName, LocalDate dateOfBirth, Gender gender, SchoolClass schoolClass) {
        this.childFirstName = firstName;
        this.childLastName = lastName;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.schoolClass = schoolClass;
    }

    public void describeParent(String firstName, String lastName, Relationship relationship, String phone, String email) {
        this.parentFirstName = firstName;
        this.parentLastName = lastName;
        this.relationship = relationship;
        this.phone = phone;
        this.email = email;
    }

    public void setSource(EnquirySource source) {
        this.source = source;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    // -------------------------------------------------------------- status

    /** New, Contacted or Closed: nothing about a visit is kept. */
    void moveTo(EnquiryStatus next, String closedReason) {
        this.status = next;
        this.visitOn = null;
        this.visitTime = null;
        this.closedReason = next == EnquiryStatus.CLOSED ? closedReason : null;
        this.statusChangedAt = Instant.now();
    }

    void bookVisit(LocalDate on, LocalTime at) {
        this.status = EnquiryStatus.VISIT_BOOKED;
        this.visitOn = on;
        this.visitTime = at;
        this.closedReason = null;
        this.statusChangedAt = Instant.now();
    }

    /** Only by admitting the child; see {@link EnquiryService#admit}. */
    void admitted(Student student) {
        this.status = EnquiryStatus.ADMITTED;
        this.student = student;
        this.closedReason = null;
        this.statusChangedAt = Instant.now();
    }

    // ------------------------------------------------------------- getters

    public UUID getUuid() {
        return uuid;
    }

    public String getEnquiryNumber() {
        return enquiryNumber;
    }

    public EnquiryStatus getStatus() {
        return status;
    }

    public EnquirySource getSource() {
        return source;
    }

    public String getChildFirstName() {
        return childFirstName;
    }

    public String getChildLastName() {
        return childLastName;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public Gender getGender() {
        return gender;
    }

    public SchoolClass getSchoolClass() {
        return schoolClass;
    }

    public String getParentFirstName() {
        return parentFirstName;
    }

    public String getParentLastName() {
        return parentLastName;
    }

    public Relationship getRelationship() {
        return relationship;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getNotes() {
        return notes;
    }

    public LocalDate getVisitOn() {
        return visitOn;
    }

    public LocalTime getVisitTime() {
        return visitTime;
    }

    public String getClosedReason() {
        return closedReason;
    }

    public Student getStudent() {
        return student;
    }

    public Instant getStatusChangedAt() {
        return statusChangedAt;
    }
}
