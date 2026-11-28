package com.schoolmanagement.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * At most {@value #PER_DAY} study-helper questions per student per school day (owner, 2026-11-28).
 *
 * <p>Kept in memory only, never in the database: the count is keyed by a code made from the school and the account
 * with a secret salt that changes each time the server starts, so it cannot be traced back to a student, and the
 * usage record still holds no user. Counts from earlier days are dropped as soon as a new day begins. A restart
 * clears every count, which errs on the side of the student.
 */
@Component
public class StudyHelperDailyLimit {

    public static final int PER_DAY = 20;

    private final byte[] salt = new byte[16];
    private final Map<String, Integer> counts = new ConcurrentHashMap<>();
    private volatile LocalDate day = LocalDate.MIN;

    public StudyHelperDailyLimit() {
        new SecureRandom().nextBytes(salt);
    }

    /** Whether this student may ask one more question today. */
    public boolean allowed(Long schoolId, Long userId, LocalDate today) {
        roll(today);
        return counts.getOrDefault(key(schoolId, userId), 0) < PER_DAY;
    }

    /** Counts one answered question. */
    public void count(Long schoolId, Long userId, LocalDate today) {
        roll(today);
        counts.merge(key(schoolId, userId), 1, Integer::sum);
    }

    private synchronized void roll(LocalDate today) {
        if (!today.equals(day)) {
            counts.clear();
            day = today;
        }
    }

    private String key(Long schoolId, Long userId) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            digest.update((schoolId + ":" + userId).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
