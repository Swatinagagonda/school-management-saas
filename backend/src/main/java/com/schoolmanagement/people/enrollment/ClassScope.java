package com.schoolmanagement.people.enrollment;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Campus → Class → Section filter every list shares.
 *
 * <p>"In Class 5 A" means one thing everywhere: enrolled there, now, in the
 * current session. Students, invoices, receipts and defaulters all filter
 * through {@link #enrolledIn}, so the same choice in the filter bar gives the
 * same children on every screen.
 *
 * <p>All three ids are optional; an id from another school simply matches
 * nothing, because the subquery is tenant-filtered like every other query.
 */
public record ClassScope(UUID campusId, UUID classId, UUID sectionId) {

    public static final ClassScope ALL = new ClassScope(null, null, null);

    public boolean narrowsByEnrollment() {
        return classId != null || sectionId != null;
    }

    /**
     * "This student is currently enrolled in the chosen class and/or section",
     * or null when neither is chosen.
     *
     * @param student a path to the student entity in the outer query
     */
    public Predicate enrolledIn(Path<?> student, CriteriaQuery<?> query, CriteriaBuilder cb) {
        if (!narrowsByEnrollment()) {
            return null;
        }
        Subquery<Long> sub = query.subquery(Long.class);
        Root<Enrollment> enrollment = sub.from(Enrollment.class);

        List<Predicate> where = new ArrayList<>();
        where.add(cb.equal(enrollment.get("student"), student));
        where.add(cb.equal(enrollment.get("status"), EnrollmentStatus.ENROLLED));
        where.add(cb.isTrue(enrollment.get("session").get("current")));
        if (classId != null) {
            where.add(cb.equal(enrollment.get("schoolClass").get("uuid"), classId));
        }
        if (sectionId != null) {
            where.add(cb.equal(enrollment.get("section").get("uuid"), sectionId));
        }
        sub.select(enrollment.get("id")).where(where.toArray(Predicate[]::new));
        return cb.exists(sub);
    }

    /** "This student belongs to the chosen campus", or null when none is chosen. */
    public Predicate onCampus(Path<?> student, CriteriaBuilder cb) {
        return campusId == null ? null : cb.equal(student.get("campus").get("uuid"), campusId);
    }
}
