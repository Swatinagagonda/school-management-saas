package com.schoolmanagement.people.student;

import com.schoolmanagement.academics.schoolclass.SchoolClass;
import com.schoolmanagement.academics.section.Section;
import com.schoolmanagement.people.enrollment.ClassScope;
import com.schoolmanagement.people.enrollment.Enrollment;
import com.schoolmanagement.people.enrollment.EnrollmentStatus;
import com.schoolmanagement.platform.session.AcademicSession;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Nulls;
import jakarta.persistence.criteria.Order;
import com.schoolmanagement.people.guardian.StudentGuardian;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Sort;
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

            // A parent's phone finds their children, however either was typed:
            // both sides are compared as digits only. Only when the search has
            // enough digits to be a phone number, so "5" does not match everyone.
            String digits = search.replaceAll("[^0-9]", "");
            if (digits.length() < MIN_PHONE_DIGITS) {
                return cb.or(byFirstName, byLastName, byFullName, byAdmissionNumber, byPhone);
            }
            Subquery<Long> parent = query.subquery(Long.class);
            Root<StudentGuardian> link = parent.from(StudentGuardian.class);
            parent.select(link.get("id")).where(
                    cb.equal(link.get("student"), root),
                    cb.like(cb.function("regexp_replace", String.class,
                            link.get("guardian").get("phone"),
                            cb.literal("[^0-9]"), cb.literal(""), cb.literal("g")),
                            "%" + digits + "%"));

            return cb.or(byFirstName, byLastName, byFullName, byAdmissionNumber, byPhone, cb.exists(parent));
        };
    }

    private static final int MIN_PHONE_DIGITS = 4;

    public static Specification<Student> hasStatus(StudentStatus status) {
        return status == null ? null : (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Student> hasGender(Gender gender) {
        return gender == null ? null : (root, query, cb) -> cb.equal(root.get("gender"), gender);
    }

    /** Campus, and current class/section enrolment -- see {@link ClassScope}. */
    public static Specification<Student> inScope(ClassScope scope) {
        if (scope == null || (scope.campusId() == null && !scope.narrowsByEnrollment())) {
            return null;
        }
        return (root, query, cb) -> cb.and(Stream.of(
                        scope.onCampus(root, cb), scope.enrolledIn(root, query, cb))
                .filter(java.util.Objects::nonNull)
                .toArray(Predicate[]::new));
    }

    /**
     * Former students (owner, 2026-11-06): Passed out, Transferred or Withdrawn, optionally only those who
     * left between two days (a school year, for the "year left" filter).
     */
    public static Specification<Student> formerStudents(java.time.LocalDate leftFrom, java.time.LocalDate leftTo) {
        return (root, query, cb) -> {
            List<Predicate> all = new java.util.ArrayList<>();
            all.add(root.get("status").in(StudentStatus.GRADUATED, StudentStatus.TRANSFERRED, StudentStatus.WITHDRAWN));
            if (leftFrom != null) {
                all.add(cb.greaterThanOrEqualTo(root.get("leftOn"), leftFrom));
            }
            if (leftTo != null) {
                all.add(cb.lessThanOrEqualTo(root.get("leftOn"), leftTo));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
    }

    /**
     * Students in no section this session (owner, 2026-11-01): the ones a section's "Add a student who isn't in
     * any class" can place. Read only; admission's "Not yet - place later" leaves students here.
     */
    public static Specification<Student> notPlaced() {
        return (root, query, cb) -> {
            Subquery<Long> placed = query.subquery(Long.class);
            Root<Enrollment> enrollment = placed.from(Enrollment.class);
            placed.select(enrollment.get("id")).where(
                    cb.equal(enrollment.get("student"), root),
                    cb.equal(enrollment.get("status"), EnrollmentStatus.ENROLLED),
                    cb.isTrue(enrollment.get("session").get("current")));
            return cb.not(cb.exists(placed));
        };
    }

    /**
     * Orders by the class and section each student is in this session, in
     * the school's class order, then by name.
     *
     * <p>Class is not a column on the student, so a Spring {@code Sort} cannot
     * name it: the current enrolment is LEFT-joined here and the order set on
     * the query. Students not in a section this session come last, whichever
     * way round. The id breaks ties, so paging never shows a student twice.
     *
     * <p>Nothing is joined or ordered for the count query, which must stay a
     * plain count over students.
     */
    public static Specification<Student> orderedByClass(Sort.Direction direction) {
        return (root, query, cb) -> {
            if (Long.class.equals(query.getResultType()) || long.class.equals(query.getResultType())) {
                return null;
            }
            Subquery<Long> current = query.subquery(Long.class);
            Root<AcademicSession> session = current.from(AcademicSession.class);
            current.select(session.get("id")).where(cb.isTrue(session.get("current")));

            Join<Student, Enrollment> enrollment = root.join(Enrollment.class, JoinType.LEFT);
            enrollment.on(
                    cb.equal(enrollment.get("student"), root),
                    cb.equal(enrollment.get("status"), EnrollmentStatus.ENROLLED),
                    cb.equal(enrollment.get("session").get("id"), current));
            Join<Enrollment, SchoolClass> schoolClass = enrollment.join("schoolClass", JoinType.LEFT);
            Join<Enrollment, Section> section = enrollment.join("section", JoinType.LEFT);

            boolean asc = direction != Sort.Direction.DESC;
            List<Order> order = List.of(
                    asc ? cb.asc(schoolClass.get("displayOrder"), Nulls.LAST)
                            : cb.desc(schoolClass.get("displayOrder"), Nulls.LAST),
                    asc ? cb.asc(schoolClass.get("name"), Nulls.LAST) : cb.desc(schoolClass.get("name"), Nulls.LAST),
                    asc ? cb.asc(section.get("name"), Nulls.LAST) : cb.desc(section.get("name"), Nulls.LAST),
                    cb.asc(root.get("firstName")),
                    cb.asc(root.get("lastName")),
                    cb.asc(root.get("id")));
            query.orderBy(order);
            return null;
        };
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
                                                ClassScope scope) {
        List<Specification<Student>> applied = Stream.of(
                        notDeleted(),
                        matching(search),
                        hasStatus(status),
                        hasGender(gender),
                        inScope(scope))
                .filter(java.util.Objects::nonNull)
                .toList();

        return Specification.allOf(applied);
    }
}
