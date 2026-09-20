package com.schoolmanagement.people.student;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link Student}.
 *
 * <p>Tenant filtering is automatic: none of these methods mentions school_id,
 * and none needs to. Hibernate's {@code @TenantId} adds the predicate and a
 * PostgreSQL policy enforces it independently.
 *
 * <p>{@code JpaSpecificationExecutor} supplies the dynamic filtering the list
 * screen needs. Building one query per combination of filters would mean
 * sixteen near-identical methods; a Specification composes them instead.
 */
public interface StudentRepository
        extends JpaRepository<Student, Long>, JpaSpecificationExecutor<Student> {

    Optional<Student> findByUuid(UUID uuid);

    Optional<Student> findByAdmissionNumber(String admissionNumber);

    boolean existsByAdmissionNumber(String admissionNumber);

    /**
     * Paged search.
     *
     * <p>The entity graph fetches the campus in the same query. Without it,
     * rendering the campus name on a page of 20 students costs 20 extra
     * queries -- the classic N+1, on the most-visited screen in the product.
     */
    @Override
    @EntityGraph(attributePaths = "campus")
    Page<Student> findAll(Specification<Student> specification, Pageable pageable);

    /** Counts towards the plan's student allowance. */
    long countByStatusAndDeletedAtIsNull(StudentStatus status);
}
