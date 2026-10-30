package com.schoolmanagement.iam.user;

import com.schoolmanagement.common.audit.BaseEntity;
import com.schoolmanagement.iam.role.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * A login account.
 *
 * <p>{@code schoolId} is null only for platform operators (SUPER_ADMIN).
 * For everyone else it is the tenant discriminator that Phase 4 enforces at
 * four separate layers.
 */
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    /** Public identifier. The API never exposes the sequential id. */
    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "school_id")
    private Long schoolId;

    /**
     * Stored lowercase; a unique index on LOWER(email) enforces that. Null
     * for a parent's or student's login that signs in by phone only (V38).
     */
    @Column(name = "email", length = 255)
    private String email;

    /**
     * The number a portal login signs in with: its guardian's or student's
     * phone, kept in step by database triggers (V38). Read-only here, so
     * saving this account can never write back a stale copy.
     */
    @Column(name = "sign_in_phone", insertable = false, updatable = false)
    private String signInPhone;

    /**
     * BCrypt hash.
     *
     * <p>Never logged, never copied into a DTO, never returned by an
     * endpoint. The only code that should read it is the authentication
     * check itself.
     */
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "first_name", nullable = false, length = 80)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 80)
    private String lastName;

    @Column(name = "phone", length = 30)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UserStatus status = UserStatus.ACTIVE;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    /**
     * EAGER on purpose, and one of the very few places that is correct.
     *
     * <p>Every authenticated request needs this user's roles and their
     * permissions to make an authorisation decision. Loading them lazily
     * would mean a second query on every single request, or a
     * LazyInitializationException once the session closes.
     */
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    protected User() {
        // Required by JPA.
    }

    public User(Long schoolId, String email, String passwordHash, String firstName, String lastName) {
        this.schoolId = schoolId;
        this.email = email == null ? null : email.toLowerCase();
        this.passwordHash = passwordHash;
        this.firstName = firstName;
        this.lastName = lastName;
    }

    // ---------------------------------------------------------------------
    // Behaviour
    // ---------------------------------------------------------------------

    public String fullName() {
        return firstName + " " + lastName;
    }

    /** A login with no email: it signs in with a code sent to its phone. */
    public boolean signsInByPhoneOnly() {
        return email == null;
    }

    public String getSignInPhone() {
        return signInPhone;
    }

    /** True for platform operators, who belong to no school. */
    public boolean isPlatformUser() {
        return schoolId == null;
    }

    /** Role codes, e.g. SCHOOL_ADMIN. Used for coarse checks and the token. */
    public Set<String> roleCodes() {
        Set<String> codes = new HashSet<>();
        roles.forEach(role -> codes.add(role.getCode()));
        return codes;
    }

    /**
     * Every permission granted by every role this user holds.
     *
     * <p>This is what endpoint authorisation actually consults.
     */
    public Set<String> permissionCodes() {
        Set<String> codes = new HashSet<>();
        roles.forEach(role -> codes.addAll(role.permissionCodes()));
        return codes;
    }

    /** Whether the account is currently locked out by failed logins. */
    public boolean isLockedOut() {
        return lockedUntil != null && lockedUntil.isAfter(Instant.now());
    }

    /**
     * Whether this account may sign in right now.
     *
     * <p>Says nothing about the password -- only about account state.
     */
    public boolean canAuthenticate() {
        return status.permitsLogin() && !isLockedOut();
    }

    /**
     * Records a failed attempt, locking the account once the threshold is hit.
     *
     * <p>Kept on the entity so the counter survives a restart and is shared
     * across application instances. An in-memory counter would reset on
     * deploy, which is precisely when an attacker would benefit.
     */
    public void recordFailedLogin(int maxAttempts, java.time.Duration lockDuration) {
        // A lock that has run out starts the count again. Without this the
        // count stayed at the limit, so after the first lock one wrong attempt
        // every 15 minutes kept anyone locked out (review pass 2, finding 4).
        if (this.lockedUntil != null && !this.lockedUntil.isAfter(Instant.now())) {
            this.failedLoginAttempts = 0;
            this.lockedUntil = null;
        }
        this.failedLoginAttempts++;
        if (this.failedLoginAttempts >= maxAttempts) {
            this.lockedUntil = Instant.now().plus(lockDuration);
        }
    }

    /** Clears the failure counter and stamps the login time. */
    public void recordSuccessfulLogin() {
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.lastLoginAt = Instant.now();
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.mustChangePassword = false;
    }

    /**
     * An administrator's reset: a temporary password the owner must replace
     * at their next sign-in (D4). Clears any lockout -- being locked out is
     * usually why the reset was asked for -- but not the account's status: a
     * suspended or revoked login stays that way.
     */
    public void setTemporaryPassword(String temporaryPasswordHash) {
        this.passwordHash = temporaryPasswordHash;
        this.mustChangePassword = true;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
    }

    /** A reset the owner completed themselves, from an emailed link. */
    public void completePasswordReset(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.mustChangePassword = false;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
    }

    public void addRole(Role role) {
        this.roles.add(role);
    }

    /**
     * Whether this account holds the <em>system</em> role with this code.
     *
     * <p>System only: a school may create its own role with the same code, and
     * a label a school typed is not a grant a migration made.
     */
    public boolean holdsSystemRole(String code) {
        return roles.stream().anyMatch(role -> role.getSchoolId() == null && role.getCode().equals(code));
    }

    /** Removes the system role with this code, if held. */
    public void removeSystemRole(String code) {
        roles.removeIf(role -> role.getSchoolId() == null && role.getCode().equals(code));
    }

    // ---------------------------------------------------------------------
    // Accessors
    // ---------------------------------------------------------------------

    public UUID getUuid() {
        return uuid;
    }

    public Long getSchoolId() {
        return schoolId;
    }

    public void setSchoolId(Long schoolId) {
        this.schoolId = schoolId;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email == null ? null : email.toLowerCase();
    }

    public String getPasswordHash() {
        return passwordHash;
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

    public UserStatus getStatus() {
        return status;
    }

    public void setStatus(UserStatus status) {
        this.status = status;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public void setEmailVerifiedAt(Instant emailVerifiedAt) {
        this.emailVerifiedAt = emailVerifiedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    public Set<Role> getRoles() {
        return roles;
    }

    /**
     * Deliberately excludes the password hash, so an accidental log or
     * debugger inspection cannot leak it.
     */
    @Override
    public String toString() {
        return "User{id=%s, email='%s', schoolId=%s, status=%s}"
                .formatted(getId(), email, schoolId, status);
    }
}
