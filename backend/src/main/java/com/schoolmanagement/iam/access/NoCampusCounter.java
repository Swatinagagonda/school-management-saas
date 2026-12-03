package com.schoolmanagement.iam.access;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

/**
 * How many students and staff have no campus (owner, 2026-12-01). A branch admin does not see them, so the principal
 * is warned when choosing a campus for an admin. Counted in the school's own transaction, where row-level security
 * already keeps it to this school; records removed (archived) are not counted.
 */
@Component
public class NoCampusCounter {

    @PersistenceContext
    private EntityManager entityManager;

    public long students() {
        return count("SELECT COUNT(*) FROM students WHERE campus_id IS NULL AND deleted_at IS NULL");
    }

    public long staff() {
        return count("SELECT COUNT(*) FROM staff WHERE campus_id IS NULL AND deleted_at IS NULL");
    }

    private long count(String sql) {
        return ((Number) entityManager.createNativeQuery(sql).getSingleResult()).longValue();
    }
}
