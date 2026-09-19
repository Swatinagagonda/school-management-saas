package com.schoolmanagement.platform.campus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link Campus}.
 *
 * <p>None of these methods mentions school_id, and none needs to: Hibernate's
 * {@code @TenantId} adds the filter to every one of them, and a PostgreSQL
 * policy enforces the same rule independently. A findAll() here returns only
 * the current tenant's campuses.
 */
public interface CampusRepository extends JpaRepository<Campus, Long> {

    Optional<Campus> findByUuid(UUID uuid);

    Optional<Campus> findByCode(String code);

    List<Campus> findAllByActiveTrueOrderByNameAsc();

    Optional<Campus> findByPrimaryTrue();

    long count();
}
