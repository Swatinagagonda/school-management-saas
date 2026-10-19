package com.schoolmanagement.marketing;

import com.schoolmanagement.common.audit.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Somebody asking for a demonstration, from the public landing page.
 *
 * <p>Extends {@link BaseEntity} and <strong>not</strong> {@code TenantAware}:
 * the sender has no school yet, which is why they are writing. There is no
 * tenant to scope the row to, so it carries no {@code school_id} and needs no
 * row-level security policy -- see the header of {@code V32__demo_requests.sql}
 * for why that exemption is the safe kind.
 *
 * <p>It holds personal data, so {@code consentAt} records the moment the
 * sender agreed to be contacted rather than a boolean that cannot say when.
 */
@Entity
@Table(name = "demo_requests")
public class DemoRequest extends BaseEntity {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "school_name", nullable = false, length = 160)
    private String schoolName;

    @Column(name = "city", nullable = false, length = 80)
    private String city;

    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "consent_at", nullable = false)
    private Instant consentAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 40)
    private DemoRequestSource source = DemoRequestSource.LANDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DemoRequestStatus status = DemoRequestStatus.NEW;

    @Column(name = "notes", length = 500)
    private String notes;

    protected DemoRequest() {
        // Required by JPA.
    }

    public DemoRequest(String fullName, String schoolName, String city,
                       String phone, String email, Instant consentAt) {
        this.fullName = fullName;
        this.schoolName = schoolName;
        this.city = city;
        this.phone = phone;
        this.email = email;
        this.consentAt = consentAt;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getFullName() {
        return fullName;
    }

    public String getSchoolName() {
        return schoolName;
    }

    public String getCity() {
        return city;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public Instant getConsentAt() {
        return consentAt;
    }

    public DemoRequestSource getSource() {
        return source;
    }

    public DemoRequestStatus getStatus() {
        return status;
    }

    public void setStatus(DemoRequestStatus status) {
        this.status = status;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
