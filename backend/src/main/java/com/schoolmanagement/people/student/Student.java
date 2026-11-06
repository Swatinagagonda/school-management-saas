package com.schoolmanagement.people.student;

import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.platform.campus.Campus;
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
import java.time.Period;
import java.util.UUID;

/**
 * A student.
 *
 * <p>Extends {@link TenantAware}, so Hibernate filters every query by school
 * and PostgreSQL enforces the same rule independently.
 *
 * <p>Note what is absent: no {@code List<Guardian>}, no attendance, no
 * invoices. Those relationships are navigated from the owning side or by an
 * explicit query, because a student accumulates hundreds of attendance rows
 * and a mapped collection invites code that loads all of them to answer a
 * question a {@code COUNT} would have answered.
 */
@Entity
@Table(name = "students")
public class Student extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    /**
     * LAZY on purpose. A student list of 200 rows would otherwise join the
     * campus 200 times to render a name most screens never show.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    /**
     * Generated once and never changed: it is printed on ID cards and fee
     * vouchers, so reassigning it would invalidate documents already issued.
     */
    @Column(name = "admission_number", nullable = false, length = 30, updatable = false)
    private String admissionNumber;

    @Column(name = "first_name", nullable = false, length = 80)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 80)
    private String lastName;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false, length = 10)
    private Gender gender;

    @Column(name = "blood_group", length = 5)
    private String bloodGroup;

    @Column(name = "nationality", length = 60)
    private String nationality;

    @Column(name = "religion", length = 60)
    private String religion;

    @Column(name = "previous_school", length = 200)
    private String previousSchool;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Column(name = "phone", length = 30)
    private String phone;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "admission_date", nullable = false)
    private LocalDate admissionDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StudentStatus status = StudentStatus.ACTIVE;

    /** The day they left the school (Withdrawn, Transferred or Passed out); null while they are here. */
    @Column(name = "left_on")
    private LocalDate leftOn;

    /** Why they left, as the office wrote it; printed on the transfer certificate. */
    @Column(name = "leaving_reason", length = 255)
    private String leavingReason;

    /**
     * Soft delete.
     *
     * <p>A student with fee or attendance history is never removed: the
     * records that reference them would either cascade away or block the
     * delete. Setting this hides the row from every list via a partial index.
     */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    /**
     * Optional portal login, mirroring {@code Staff.user}.
     *
     * <p>LAZY because almost nothing that loads a student needs the account,
     * and a partial unique index guarantees at most one student row per user.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    protected Student() {
        // Required by JPA.
    }

    public Student(String admissionNumber, String firstName, String lastName,
                   LocalDate dateOfBirth, Gender gender, LocalDate admissionDate) {
        this.admissionNumber = admissionNumber;
        this.firstName = firstName;
        this.lastName = lastName;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.admissionDate = admissionDate;
    }

    // ---------------------------------------------------------------------
    // Behaviour
    // ---------------------------------------------------------------------

    public String fullName() {
        return firstName + " " + lastName;
    }

    /** Age in whole years today. Derived, never stored -- it changes daily. */
    public int age() {
        return Period.between(dateOfBirth, LocalDate.now()).getYears();
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void markDeleted() {
        if (this.deletedAt == null) {
            this.deletedAt = Instant.now();
            this.status = StudentStatus.INACTIVE;
        }
    }

    public void restore() {
        this.deletedAt = null;
    }

    // ---------------------------------------------------------------------
    // Accessors
    // ---------------------------------------------------------------------

    public UUID getUuid() {
        return uuid;
    }

    public Campus getCampus() {
        return campus;
    }

    public void setCampus(Campus campus) {
        this.campus = campus;
    }

    public String getAdmissionNumber() {
        return admissionNumber;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public Gender getGender() {
        return gender;
    }

    public void setGender(Gender gender) {
        this.gender = gender;
    }

    public String getBloodGroup() {
        return bloodGroup;
    }

    public void setBloodGroup(String bloodGroup) {
        this.bloodGroup = bloodGroup;
    }

    public String getNationality() {
        return nationality;
    }

    public void setNationality(String nationality) {
        this.nationality = nationality;
    }

    public String getReligion() {
        return religion;
    }

    public void setReligion(String religion) {
        this.religion = religion;
    }

    public String getPreviousSchool() {
        return previousSchool;
    }

    public void setPreviousSchool(String previousSchool) {
        this.previousSchool = previousSchool;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public void setPhotoUrl(String photoUrl) {
        this.photoUrl = photoUrl;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public LocalDate getAdmissionDate() {
        return admissionDate;
    }

    public void setAdmissionDate(LocalDate admissionDate) {
        this.admissionDate = admissionDate;
    }

    public StudentStatus getStatus() {
        return status;
    }

    public void setStatus(StudentStatus status) {
        this.status = status;
    }

    public LocalDate getLeftOn() {
        return leftOn;
    }

    public String getLeavingReason() {
        return leavingReason;
    }

    /** Records leaving, or clears it (both null) when a student comes back. */
    public void setLeft(LocalDate leftOn, String leavingReason) {
        this.leftOn = leftOn;
        this.leavingReason = leavingReason;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    /** The portal login, or null when this student has none. */
    public User getUser() {
        return user;
    }

    /**
     * Links the portal login.
     *
     * <p>Only portal provisioning calls this. There is no unlink: a revoked
     * login stays linked so its history still names the student.
     */
    public void linkAccount(User user) {
        this.user = user;
    }
}
