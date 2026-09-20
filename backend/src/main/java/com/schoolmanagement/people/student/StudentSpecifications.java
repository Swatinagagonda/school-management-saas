package com.schoolmanagement.people.student;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Composable filters for the student list.
 *
 * <p>Specifications rather than a method per filter combination: with search,
 * status, gender and campus, a derived-query approach would need sixteen
 * near-identical methods, and each new filter would double that. Here each
 * predicate is written once and combined at call time.
 *
 * <p>Every one of these is applied <em>on top of</em> the tenant filter, which
 * Hibernate adds automatically. None of them mentions school_id, and none
 * should: making tenancy a filter someone has to remember is exactly the
 * mistake the whole design avoids.
 */
public final class StudentSpecifications {

    private StudentSpecifications() {
    }

    /**
     * Excludes soft-deleted rows.
     *
     * <p>Applied to every list query. A deleted student is not "a student with
     * a flag" to the rest of the product -- it is gone.
     */
    public static Specification<Student> notDeleted() {
        return (root, query, cb) -> cb.isNull(root.get("deletedAt"));
    }

    /**
     * Case-insensitive search across name and admission number.
     *
     * <p>Backed by the trigram GIN indexes created in V6. A leading-wildcard
     * LIKE cannot use a B-tree index at all, which is why those indexes exist.
     */
    public static Specification<Student> matching(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        String pattern = "%" + search.trim().toLowerCase() + "%";

        return (root, query, cb) -> {
            Predicate byFirstName = cb.like(cb.lower(root.get("firstName")), pattern);
            Predicate byLastName = cb.like(cb.lower(root.get("lastName")), pattern);
            Predicate byFullName = cb.like(
                    cb.lower(cb.concat(cb.concat(root.get("firstName"), " "), root.get("lastName"))),
                    pattern);
            Predicate byAdmissionNumber = cb.like(cb.lower(root.get("admissionNumber")), pattern);
            Predicate byPhone = cb.like(cb.lower(root.get("phone")), pattern);

            return cb.or(byFirstName, byLastName, byFullName, byAdmissionNumber, byPhone);
        };
    }

    public static Specification<Student> hasStatus(StudentStatus status) {
        return status == null ? null : (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Student> hasGender(Gender gender) {
        return gender == null ? null : (root, query, cb) -> cb.equal(root.get("gender"), gender);
    }

    public static Specification<Student> inCampus(UUID campusUuid) {
        return campusUuid == null
                ? null
                : (root, query, cb) -> cb.equal(root.get("campus").get("uuid"), campusUuid);
    }

    /**
     * Combines the filters, ignoring the ones that were not supplied.
     *
     * <p>Nulls are stripped before combining. {@code Specification.allOf}
     * rejects a null element outright rather than skipping it, so an absent
     * filter would throw instead of simply contributing no predicate.
     */
    public static Specification<Student> filter(String search,
                                                StudentStatus status,
                                                Gender gender,
                                                UUID campusUuid) {
        List<Specification<Student>> applied = Stream.of(
                        notDeleted(),
                        matching(search),
                        hasStatus(status),
                        hasGender(gender),
                        inCampus(campusUuid))
                .filter(java.util.Objects::nonNull)
                .toList();

        return Specification.allOf(applied);
    }
}
