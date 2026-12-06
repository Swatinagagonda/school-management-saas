package com.schoolmanagement.people.idcard;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** A school's saved card styles; row-level security keeps every query to the school in view. */
public interface IdCardStyleRepository extends JpaRepository<IdCardStyle, Long> {

    Optional<IdCardStyle> findByUuid(UUID uuid);

    List<IdCardStyle> findAllByOrderByKindAscNameAsc();

    boolean existsByKindAndNameIgnoreCase(String kind, String name);
}
