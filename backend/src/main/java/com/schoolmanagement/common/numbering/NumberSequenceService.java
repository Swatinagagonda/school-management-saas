package com.schoolmanagement.common.numbering;

import com.schoolmanagement.tenant.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;

/**
 * Allocates human-readable document numbers, one sequence per school.
 *
 * <p><strong>Why not a PostgreSQL SEQUENCE.</strong> A sequence is global to
 * the database, so School A and School B would draw from the same counter.
 * Each would see its own numbers jump unpredictably -- A gets 1, 4, 7 -- which
 * looks like lost records to anyone auditing a fee book.
 *
 * <p><strong>Why this is concurrency-safe.</strong> The allocation is a single
 * {@code UPDATE ... RETURNING}, which locks the school's sequence row until the
 * caller's transaction ends. Two fee counters allocating at the same instant
 * are serialised by the database, so they cannot receive the same number. A
 * read-then-write in Java would not be safe: both would read the same value
 * before either wrote.
 *
 * <p><strong>Gaps, stated plainly.</strong> Because the increment is part of
 * the caller's transaction, a rollback undoes it too, and the next caller --
 * who was waiting on the row lock -- gets the same number: no gap
 * (OnlinePaymentConcurrencyTest checks 50 at once). The cost is that numbering
 * in one school is serialised until each caller commits, so keep the work
 * after {@link #next} short.
 */
@Service
public class NumberSequenceService {

    /** Sequence keys. Constants rather than loose strings, so a typo is a compile error. */
    public static final String ADMISSION = "ADMISSION";
    public static final String EMPLOYEE = "EMPLOYEE";
    public static final String INVOICE = "INVOICE";
    public static final String RECEIPT = "RECEIPT";
    public static final String SALARY = "SALARY";
    public static final String LOAN = "LOAN";
    public static final String LOAN_RECEIPT = "LOAN_RECEIPT";
    public static final String ENQUIRY = "ENQUIRY";

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Allocates the next number for a sequence, creating the sequence on first use.
     *
     * <p>Joins the caller's transaction on purpose: an admission number must
     * be consumed if and only if the student is actually created.
     *
     * @param key    one of the constants on this class
     * @param prefix e.g. "ADM"; combined with the year and a padded counter
     * @return a formatted number such as {@code ADM-2026-000042}
     */
    @Transactional
    public String next(String key, String prefix) {
        Long schoolId = TenantContext.require();

        // Create on first use. ON CONFLICT DO NOTHING makes this safe when two
        // requests race to create the same sequence.
        entityManager.createNativeQuery("""
                        INSERT INTO number_sequences (school_id, sequence_key, prefix, current_value)
                        VALUES (:schoolId, :key, :prefix, 0)
                        ON CONFLICT (school_id, sequence_key) DO NOTHING
                        """)
                .setParameter("schoolId", schoolId)
                .setParameter("key", key)
                .setParameter("prefix", prefix)
                .executeUpdate();

        // Atomic increment. The row lock this takes is what makes concurrent
        // allocation safe.
        Number value = (Number) entityManager.createNativeQuery("""
                        UPDATE number_sequences
                           SET current_value = current_value + 1,
                               updated_at = NOW()
                         WHERE school_id = :schoolId AND sequence_key = :key
                        RETURNING current_value
                        """)
                .setParameter("schoolId", schoolId)
                .setParameter("key", key)
                .getSingleResult();

        return format(prefix, value.longValue());
    }

    /**
     * {@code ADM-2026-000042}.
     *
     * <p>Six digits of padding sorts correctly as text and covers a million
     * records per school per year, which is far beyond any real school.
     */
    private String format(String prefix, long value) {
        return "%s-%d-%06d".formatted(prefix, Year.now().getValue(), value);
    }
}
