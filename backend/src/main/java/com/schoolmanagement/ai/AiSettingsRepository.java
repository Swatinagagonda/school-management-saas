package com.schoolmanagement.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Its lookups open their own read transaction, so row-level security sees the current school outside a service transaction. */
public interface AiSettingsRepository extends JpaRepository<AiSettings, Long> {

    /** The current school's row (row-level security shows only that school's). */
    @Transactional(readOnly = true)
    Optional<AiSettings> findFirstByOrderByIdAsc();
}
