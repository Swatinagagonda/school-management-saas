package com.schoolmanagement.iam.phone;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface PhoneSignInCodeRepository extends JpaRepository<PhoneSignInCode, Long> {

    /** How many codes this number was sent since then: the per-number limits. */
    long countByPhoneKeyAndCreatedAtAfter(String phoneKey, Instant since);

    /** The newest code for this number. Only the newest one can work. */
    Optional<PhoneSignInCode> findFirstByPhoneKeyOrderByCreatedAtDescIdDesc(String phoneKey);

    Optional<PhoneSignInCode> findByChoiceHash(String choiceHash);

    /** A new code replaces the old ones. */
    @Modifying
    @Query("UPDATE PhoneSignInCode c SET c.usedAt = :now WHERE c.phoneKey = :key AND c.usedAt IS NULL")
    void retireAll(@Param("key") String phoneKey, @Param("now") Instant now);

    /** Codes are needed for a day at most (the daily limit counts them). */
    @Modifying
    @Query("DELETE FROM PhoneSignInCode c WHERE c.createdAt < :before")
    int deleteOlderThan(@Param("before") Instant before);
}
