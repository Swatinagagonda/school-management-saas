package com.schoolmanagement.platform.school;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link School}.
 *
 * <p>This repository is deliberately NOT tenant-filtered: schools are the
 * tenants. Every other repository added from Phase 4 onwards is filtered
 * automatically by Hibernate, and additionally by a PostgreSQL row-level
 * security policy.
 */
public interface SchoolRepository extends JpaRepository<School, Long> {

    /** Lookup by the public identifier. The API never exposes the numeric id. */
    Optional<School> findByUuid(UUID uuid);

    Optional<School> findBySubdomain(String subdomain);

    Optional<School> findByCode(String code);

    /**
     * Case-insensitive existence check for signup.
     *
     * <p>Subdomains are stored lowercase, but checking case-insensitively
     * stops "GreenValley" being accepted after "greenvalley" was taken.
     */
    boolean existsBySubdomainIgnoreCase(String subdomain);

    boolean existsByCodeIgnoreCase(String code);

    long countByStatus(SchoolStatus status);
}
