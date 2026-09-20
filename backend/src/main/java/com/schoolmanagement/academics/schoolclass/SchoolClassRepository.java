package com.schoolmanagement.academics.schoolclass;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant-filtered automatically by Hibernate and by a PostgreSQL policy. */
public interface SchoolClassRepository extends JpaRepository<SchoolClass, Long> {

    Optional<SchoolClass> findByUuid(UUID uuid);

    List<SchoolClass> findAllByDeletedAtIsNullOrderByDisplayOrderAscNameAsc();

    Optional<SchoolClass> findByNameAndDeletedAtIsNull(String name);

    long countByDeletedAtIsNull();
}
