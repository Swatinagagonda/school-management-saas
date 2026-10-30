package com.schoolmanagement.iam.phone;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** One code sent to one number (V38). The code itself is never kept, only its hash. */
@Entity
@Table(name = "phone_sign_in_codes")
public class PhoneSignInCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "phone_key", nullable = false, length = 10, updatable = false)
    private String phoneKey;

    @Column(name = "code_hash", nullable = false, length = 100, updatable = false)
    private String codeHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "choice_hash", length = 64)
    private String choiceHash;

    @Column(name = "choice_expires_at")
    private Instant choiceExpiresAt;

    @Column(name = "choice_used_at")
    private Instant choiceUsedAt;

    @Column(name = "ip_address", length = 64, updatable = false)
    private String ipAddress;

    protected PhoneSignInCode() {
        // Required by JPA.
    }

    PhoneSignInCode(String phoneKey, String codeHash, Instant expiresAt, String ipAddress) {
        this.phoneKey = phoneKey;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
        this.ipAddress = ipAddress;
    }

    boolean isLive(Instant now) {
        return usedAt == null && expiresAt.isAfter(now);
    }

    /** A wrong code; at {@code max} the code is used up. */
    void recordWrongAttempt(int max, Instant now) {
        attempts++;
        if (attempts >= max) {
            usedAt = now;
        }
    }

    void use(Instant now) {
        usedAt = now;
    }

    /** The code was right and the number has several logins: the person chooses one with this. */
    void allowChoice(String hash, Instant until) {
        choiceHash = hash;
        choiceExpiresAt = until;
    }

    boolean choiceIsLive(Instant now) {
        return choiceHash != null && choiceUsedAt == null && choiceExpiresAt != null && choiceExpiresAt.isAfter(now);
    }

    void useChoice(Instant now) {
        choiceUsedAt = now;
    }

    String getPhoneKey() {
        return phoneKey;
    }

    String getCodeHash() {
        return codeHash;
    }

    int getAttempts() {
        return attempts;
    }
}
