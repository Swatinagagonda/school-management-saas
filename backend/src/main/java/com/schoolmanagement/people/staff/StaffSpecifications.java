package com.schoolmanagement.people.staff;

import com.schoolmanagement.people.student.Gender;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Composable filters for the staff list.
 *
 * <p>Each predicate is written once and combined at call time, rather than a
 * derived-query method per combination of filters.
 *
 * <p>Every one applies on top of the tenant filter that Hibernate adds
 * automatically. None mentions school_id, and none should.
 */
public final class StaffSpecifications {

    private StaffSpecifications() {
    }

    /** Excludes soft-deleted rows. Applied to every list query. */
    public static Specification<Staff> notDeleted() {
        return (root, query, cb) -> cb.isNull(root.get("deletedAt"));
    }

    /**
     * Case-insensitive search across name, employee number, phone and designation.
     *
     * <p>Backed by the trigram GIN indexes created in V7.
     */
    public static Specification<Staff> matching(String search) {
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
            Predicate byEmployeeNumber = cb.like(cb.lower(root.get("employeeNumber")), pattern);
            Predicate byPhone = cb.like(cb.lower(root.get("phone")), pattern);
            Predicate byDesignation = cb.like(cb.lower(root.get("designation")), pattern);

            return cb.or(byFirstName, byLastName, byFullName,
                    byEmployeeNumber, byPhone, byDesignation);
        };
    }

    public static Specification<Staff> hasType(StaffType type) {
        return type == null ? null : (root, query, cb) -> cb.equal(root.get("staffType"), type);
    }

    public static Specification<Staff> hasStatus(StaffStatus status) {
        return status == null ? null : (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Staff> hasGender(Gender gender) {
        return gender == null ? null : (root, query, cb) -> cb.equal(root.get("gender"), gender);
    }

    public static Specification<Staff> inCampus(UUID campusUuid) {
        return campusUuid == null
                ? null
                : (root, query, cb) -> cb.equal(root.get("campus").get("uuid"), campusUuid);
    }

    /**
     * Combines the filters, ignoring those not supplied.
     *
     * <p>Nulls are stripped first: {@code Specification.allOf} rejects a null
     * element outright rather than skipping it, so an absent filter would
     * throw instead of contributing no predicate.
     */
    public static Specification<Staff> filter(String search,
                                              StaffType type,
                                              StaffStatus status,
                                              Gender gender,
                                              UUID campusUuid) {
        List<Specification<Staff>> applied = Stream.of(
                        notDeleted(),
                        matching(search),
                        hasType(type),
                        hasStatus(status),
                        hasGender(gender),
                        inCampus(campusUuid))
                .filter(Objects::nonNull)
                .toList();

        return Specification.allOf(applied);
    }
}
