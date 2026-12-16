package com.schoolmanagement.people.staff;

import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.people.student.Gender;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.UUID;

/**
 * An employee of the school.
 *
 * <p>Deliberately one table for teachers, accountants and support staff
 * rather than three. They share almost every field, and the differences are
 * captured by {@link StaffType}. Separate tables would mean three copies of
 * the same payroll and contact logic, and a query for "everyone employed
 * here" would need a union.
 *
 * <p>Reuses {@link Gender} from the students package rather than declaring a
 * second identical enum: two enums with the same values are two places to
 * update and one to forget.
 */
@Entity
@Table(name = "staff")
public class Staff extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id")
    private Campus campus;

    /**
     * Generated once and never changed: it appears on payroll records and
     * experience certificates already issued.
     */
    @Column(name = "employee_number", nullable = false, length = 30, updatable = false)
    private String employeeNumber;

    @Column(name = "first_name", nullable = false, length = 80)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 80)
    private String lastName;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false, length = 10)
    private Gender gender;

    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Column(name = "designation", nullable = false, length = 100)
    private String designation;

    @Column(name = "department", length = 100)
    private String department;

    /** Optional; printed on the staff ID card when the school chooses (V41). */
    @Column(name = "blood_group", length = 5)
    private String bloodGroup;

    @Enumerated(EnumType.STRING)
    @Column(name = "staff_type", nullable = false, length = 20)
    private StaffType staffType;

    @Column(name = "joining_date", nullable = false)
    private LocalDate joiningDate;

    /** The last working day of someone who has left (Resigned or Terminated); empty while they work here (V85). */
    @Column(name = "left_on")
    private LocalDate leftOn;

    @Column(name = "qualification", length = 200)
    private String qualification;

    @Column(name = "experience_years")
    private Integer experienceYears;

    /**
     * Monthly basic salary.
     *
     * <p>{@code BigDecimal}, never {@code double}. A double cannot represent
     * 0.1 exactly, so a payroll run that repeats the arithmetic drifts -- and
     * a salary that is a paisa out every month is indistinguishable from
     * fraud to an auditor.
     */
    @Column(name = "basic_salary", precision = 12, scale = 2)
    private BigDecimal basicSalary;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StaffStatus status = StaffStatus.ACTIVE;

    /**
     * Optional login account.
     *
     * <p>LAZY because most screens that load staff never need the account,
     * and a unique index guarantees at most one staff record per user.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** What the QR code on this person's ID card carries; see {@link CheckinToken}. */
    @Column(name = "checkin_token", nullable = false, length = 64)
    private String checkinToken = CheckinToken.generate();

    /** When the office switched this person's card off; null while it works (V42). */
    @Column(name = "card_switched_off_at")
    private Instant cardSwitchedOffAt;

    @Column(name = "card_switched_off_reason", length = 200)
    private String cardSwitchedOffReason;

    /** The user who switched it off. */
    @Column(name = "card_switched_off_by")
    private Long cardSwitchedOffBy;

    protected Staff() {
        // Required by JPA.
    }

    public Staff(String employeeNumber, String firstName, String lastName, Gender gender,
                 String phone, String designation, StaffType staffType, LocalDate joiningDate) {
        this.employeeNumber = employeeNumber;
        this.firstName = firstName;
        this.lastName = lastName;
        this.gender = gender;
        this.phone = phone;
        this.designation = designation;
        this.staffType = staffType;
        this.joiningDate = joiningDate;
    }

    // ---------------------------------------------------------------------
    // Behaviour
    // ---------------------------------------------------------------------

    public String fullName() {
        return firstName + " " + lastName;
    }

    /** Age in whole years, or null when no date of birth is recorded. */
    public Integer age() {
        return dateOfBirth == null ? null : Period.between(dateOfBirth, LocalDate.now()).getYears();
    }

    /** Completed years of service today. */
    public int yearsOfService() {
        return Period.between(joiningDate, LocalDate.now()).getYears();
    }

    public boolean hasLogin() {
        return user != null;
    }

    public boolean canTeach() {
        return staffType.canTeach() && status.isCurrentlyEmployed();
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void markDeleted() {
        if (this.deletedAt == null) {
            this.deletedAt = Instant.now();
        }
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

    public String getEmployeeNumber() {
        return employeeNumber;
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

    /** A new card: the old card's QR code stops working at once, and the new one is switched on. */
    public void reissueCheckinToken() {
        this.checkinToken = CheckinToken.generate();
        switchCardOn();
    }

    /** The card stops working -- verify page and check-in -- until switched on again; the code is kept. */
    public void switchCardOff(String reason, Long by, Instant at) {
        this.cardSwitchedOffAt = at;
        this.cardSwitchedOffReason = reason;
        this.cardSwitchedOffBy = by;
    }

    public void switchCardOn() {
        this.cardSwitchedOffAt = null;
        this.cardSwitchedOffReason = null;
        this.cardSwitchedOffBy = null;
    }

    public boolean isCardOn() {
        return cardSwitchedOffAt == null;
    }

    public Instant getCardSwitchedOffAt() {
        return cardSwitchedOffAt;
    }

    public String getCardSwitchedOffReason() {
        return cardSwitchedOffReason;
    }

    public Long getCardSwitchedOffBy() {
        return cardSwitchedOffBy;
    }

    public String getCheckinToken() {
        return checkinToken;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public void setPhotoUrl(String photoUrl) {
        this.photoUrl = photoUrl;
    }

    public String getDesignation() {
        return designation;
    }

    public void setDesignation(String designation) {
        this.designation = designation;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public String getBloodGroup() {
        return bloodGroup;
    }

    public void setBloodGroup(String bloodGroup) {
        this.bloodGroup = bloodGroup;
    }

    public StaffType getStaffType() {
        return staffType;
    }

    public void setStaffType(StaffType staffType) {
        this.staffType = staffType;
    }

    public LocalDate getLeftOn() {
        return leftOn;
    }

    public void setLeftOn(LocalDate leftOn) {
        this.leftOn = leftOn;
    }

    public LocalDate getJoiningDate() {
        return joiningDate;
    }

    public void setJoiningDate(LocalDate joiningDate) {
        this.joiningDate = joiningDate;
    }

    public String getQualification() {
        return qualification;
    }

    public void setQualification(String qualification) {
        this.qualification = qualification;
    }

    public Integer getExperienceYears() {
        return experienceYears;
    }

    public void setExperienceYears(Integer experienceYears) {
        this.experienceYears = experienceYears;
    }

    public BigDecimal getBasicSalary() {
        return basicSalary;
    }

    public void setBasicSalary(BigDecimal basicSalary) {
        this.basicSalary = basicSalary;
    }

    public StaffStatus getStatus() {
        return status;
    }

    public void setStatus(StaffStatus status) {
        this.status = status;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
