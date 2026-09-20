package com.schoolmanagement.finance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access for {@link FeeHead}.
 *
 * <p>Tenant filtering is automatic: no method mentions school_id and none
 * needs to. Hibernate's {@code @TenantId} adds the predicate and a PostgreSQL
 * policy enforces it independently.
 */
public interface FeeHeadRepository extends JpaRepository<FeeHead, Long> {

    Optional<FeeHead> findByUuid(UUID uuid);

    Optional<FeeHead> findByCodeAndDeletedAtIsNull(String code);

    List<FeeHead> findAllByDeletedAtIsNullOrderByDisplayOrderAscNameAsc();
}
