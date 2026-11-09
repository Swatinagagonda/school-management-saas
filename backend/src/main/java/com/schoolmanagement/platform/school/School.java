package com.schoolmanagement.platform.school;

import com.schoolmanagement.common.audit.BaseEntity;
import com.schoolmanagement.platform.plan.Plan;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A school. <strong>This is the tenant root.</strong>
 *
 * <p>Every business record added in later phases carries a {@code school_id}
 * pointing at this table, and that column is what the four isolation layers in
 * Phase 4 filter on.
 *
 * <p>Note what is <em>absent</em>: there is no {@code List<Student>},
 * {@code List<Staff>} or any other collection. The relationship is
 * unidirectional from the child, for two reasons:
 *
 * <ul>
 *   <li>A school has thousands of students. A mapped collection invites code
 *       that loads all of them to answer a question a {@code COUNT} would have
 *       answered.</li>
 *   <li>Bidirectional graphs are the usual source of Jackson infinite
 *       recursion and lazy-initialisation errors. DTOs at the API boundary
 *       prevent those from reaching a client, but not having the cycle at all
 *       prevents them from existing.</li>
 * </ul>
 */
@Entity
@Table(name = "schools")
public class School extends BaseEntity {

    /**
     * Public identifier, exposed by the API in place of the sequential id.
     *
     * <p>Generated in Java rather than by the database default, so the value
     * is available the instant the object is constructed. A DB-generated value
     * is null until the row is re-read, which breaks any flow that creates a
     * record and immediately returns or signs its public id.
     */
    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    /** Short immutable code, used as a prefix in document numbering. */
    @Column(name = "code", nullable = false, length = 20, updatable = false)
    private String code;

    /** DNS-safe slug, e.g. "greenvalley" in greenvalley.example.com. */
    @Column(name = "subdomain", nullable = false, length = 63)
    private String subdomain;

    /**
     * LAZY on purpose: most code that loads a school does not need its plan,
     * and an EAGER association here would join on every single query.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private Plan plan;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SchoolStatus status = SchoolStatus.TRIAL;

    @Column(name = "trial_ends_at")
    private Instant trialEndsAt;

    /**
     * The running number behind the school ID (SCH001), given by the database
     * on insert and never changed (owner, 2026-11-07; a trigger refuses it).
     */
    @Generated
    @Column(name = "school_number", insertable = false, updatable = false)
    private Long schoolNumber;

    /** The last day a paying school is covered; null before its first payment. */
    @Column(name = "paid_until")
    private LocalDate paidUntil;

    /** The Super Admin's notes on this school. Never shown to the school. */
    @Column(name = "platform_notes", columnDefinition = "text")
    private String platformNotes;

    /** One of the many schools the automated tests made; hidden from the Super Admin's list by default (V54). */
    @Column(name = "is_test", nullable = false)
    private boolean test;

    /**
     * The public demo school (owner, 2026-11-09, V58): marked when it is made,
     * never changed after (a trigger refuses it), so cleaning up demo schools
     * can never reach a real one. Read-only for visitors, no plan dates, no
     * payments, and left out of everything the Super Admin counts.
     */
    @Column(name = "is_demo", nullable = false, updatable = false)
    private boolean demo;

    /** The running number behind a demo school's ID (DEMO-001); the database gives it. Null for real schools. */
    @Generated
    @Column(name = "demo_number", insertable = false, updatable = false)
    private Long demoNumber;

    /** When this demo copy was fully built (V59). Until then the demo sign-in never opens it. */
    @Column(name = "demo_ready_at")
    private Instant demoReadyAt;

    @Column(name = "email", length = 255)
    private String email;

    @Column(name = "phone", length = 30)
    private String phone;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "country", length = 100)
    private String country;

    @Column(name = "logo_url", length = 500)
    private String logoUrl;

    /** The school's own ID card design (V40); null for the default. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "id_card_design", columnDefinition = "jsonb")
    private IdCardDesign idCardDesign;

    /** The principal's signature for ID cards (V39): a storage key. */
    @Column(name = "signature_url", length = 500)
    private String signatureUrl;

    @Column(name = "timezone", nullable = false, length = 50)
    private String timezone = "Asia/Kolkata";

    @Column(name = "currency", nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "locale", nullable = false, length = 10)
    private String locale = "en-IN";

    /**
     * Per-school preferences, stored as JSONB.
     *
     * <p>{@code @JdbcTypeCode(SqlTypes.JSON)} tells Hibernate to serialise the
     * record to JSON rather than trying to map it as an embeddable. Never
     * null: a school always has settings, defaulted rather than absent, so no
     * caller has to null-check them.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "settings", nullable = false, columnDefinition = "jsonb")
    private SchoolSettings settings = SchoolSettings.defaults();

    protected School() {
        // Required by JPA.
    }

    public School(String name, String code, String subdomain, Plan plan) {
        this.name = name;
        this.code = code;
        this.subdomain = subdomain;
        this.plan = plan;
    }

    /** Whether users of this school may sign in. */
    public boolean permitsLogin() {
        return status.permitsLogin();
    }

    /** Whether this school may create or modify records. */
    public boolean permitsWrites() {
        return status.permitsWrites();
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCode() {
        return code;
    }

    public String getSubdomain() {
        return subdomain;
    }

    public void setSubdomain(String subdomain) {
        this.subdomain = subdomain;
    }

    public Plan getPlan() {
        return plan;
    }

    public void setPlan(Plan plan) {
        this.plan = plan;
    }

    public SchoolStatus getStatus() {
        return status;
    }

    public void setStatus(SchoolStatus status) {
        this.status = status;
    }

    public Instant getTrialEndsAt() {
        return trialEndsAt;
    }

    public void setTrialEndsAt(Instant trialEndsAt) {
        this.trialEndsAt = trialEndsAt;
    }

    public Long getSchoolNumber() {
        return schoolNumber;
    }

    /** The school ID people see and quote: SCH001, SCH002, ... SCH1000; a demo school's is DEMO-001. */
    public String getSchoolId() {
        return demo ? SchoolIds.formatDemo(demoNumber) : SchoolIds.format(schoolNumber);
    }

    public boolean isDemo() {
        return demo;
    }

    public Long getDemoNumber() {
        return demoNumber;
    }

    public Instant getDemoReadyAt() {
        return demoReadyAt;
    }

    /** The demo copy is complete: from now on the demo sign-in may open it, and it is read-only. */
    public void markDemoReady(Instant at) {
        if (!demo) {
            throw new IllegalStateException("Only a demo school is marked ready");
        }
        this.demoReadyAt = at;
    }

    /** A demo copy still being built: only the builder holds a sign-in for it. */
    public boolean isDemoBeingBuilt() {
        return demo && demoReadyAt == null;
    }

    /** A new demo school. Only the demo builder makes these; the mark cannot be set later. */
    public static School demo(String name, String code, String subdomain, Plan plan) {
        School school = new School(name, code, subdomain, plan);
        school.demo = true;
        school.status = SchoolStatus.ACTIVE;
        return school;
    }

    public LocalDate getPaidUntil() {
        return paidUntil;
    }

    public void setPaidUntil(LocalDate paidUntil) {
        this.paidUntil = paidUntil;
    }

    public boolean isTest() {
        return test;
    }

    public void setTest(boolean test) {
        this.test = test;
    }

    public String getPlatformNotes() {
        return platformNotes;
    }

    public void setPlatformNotes(String platformNotes) {
        this.platformNotes = platformNotes;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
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

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public void setLogoUrl(String logoUrl) {
        this.logoUrl = logoUrl;
    }

    public IdCardDesign getIdCardDesign() {
        return idCardDesign;
    }

    public void setIdCardDesign(IdCardDesign idCardDesign) {
        this.idCardDesign = idCardDesign;
    }

    public String getSignatureUrl() {
        return signatureUrl;
    }

    public void setSignatureUrl(String signatureUrl) {
        this.signatureUrl = signatureUrl;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public SchoolSettings getSettings() {
        return settings;
    }

    public void setSettings(SchoolSettings settings) {
        this.settings = settings == null ? SchoolSettings.defaults() : settings;
    }

    public String getLocale() {
        return locale;
    }

    public void setLocale(String locale) {
        this.locale = locale;
    }
}
