package com.schoolmanagement.people.guardian;

import com.schoolmanagement.iam.user.User;
import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A parent or other adult responsible for one or more students.
 *
 * <p>Modelled separately from the student rather than as columns on it,
 * because one guardian commonly has several children at the same school.
 * Duplicating the parent per child would mean a phone number change had to be
 * applied several times, and the family fee report would have nothing to
 * group by.
 */
@Entity
@Table(name = "guardians")
public class Guardian extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "first_name", nullable = false, length = 80)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 80)
    private String lastName;

    /** Required: the primary channel for attendance and fee alerts. */
    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "alternate_phone", length = 30)
    private String alternatePhone;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "occupation", length = 100)
    private String occupation;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** The parent asked not to receive SMS or WhatsApp alerts (V28). */
    @Column(name = "alerts_opt_out", nullable = false)
    private boolean alertsOptOut;

    /** The day the parent agreed to WhatsApp messages; null until they do (V28). */
    @Column(name = "whatsapp_agreed_on")
    private java.time.LocalDate whatsappAgreedOn;

    /**
     * Optional portal login, mirroring {@code Staff.user}.
     *
     * <p>LAZY because nearly every screen that loads a guardian never needs the
     * account, and a partial unique index guarantees at most one guardian row
     * per user. The same user may also be linked from a staff row: a teacher
     * whose own child is at the school holds one account with both roles.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    protected Guardian() {
        // Required by JPA.
    }

    public Guardian(String firstName, String lastName, String phone) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.phone = phone;
    }

    public String fullName() {
        return firstName + " " + lastName;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void markDeleted() {
        if (this.deletedAt == null) {
            this.deletedAt = Instant.now();
        }
    }

    public UUID getUuid() {
        return uuid;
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

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getAlternatePhone() {
        return alternatePhone;
    }

    public void setAlternatePhone(String alternatePhone) {
        this.alternatePhone = alternatePhone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getOccupation() {
        return occupation;
    }

    public void setOccupation(String occupation) {
        this.occupation = occupation;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public boolean isAlertsOptOut() {
        return alertsOptOut;
    }

    public void setAlertsOptOut(boolean alertsOptOut) {
        this.alertsOptOut = alertsOptOut;
    }

    public java.time.LocalDate getWhatsappAgreedOn() {
        return whatsappAgreedOn;
    }

    public void setWhatsappAgreedOn(java.time.LocalDate whatsappAgreedOn) {
        this.whatsappAgreedOn = whatsappAgreedOn;
    }

    /** The portal login, or null when this guardian has none. */
    public User getUser() {
        return user;
    }

    /**
     * Links the portal login.
     *
     * <p>Only portal provisioning calls this, after checking the account is in
     * this school and is not already linked elsewhere. There is no unlink:
     * a revoked login stays linked so its history still names the guardian.
     */
    public void linkAccount(User user) {
        this.user = user;
    }
}
