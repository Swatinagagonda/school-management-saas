package com.schoolmanagement.ai;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** The current school's AI settings (the tenant filter picks the school). */
public interface AiSettingsRepository extends JpaRepository<AiSettings, Long> {

    Optional<AiSettings> findFirstByOrderByIdAsc();
}
