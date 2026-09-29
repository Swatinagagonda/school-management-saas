package com.schoolmanagement.finance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FeeSettingsRepository extends JpaRepository<FeeSettings, Long> {

    /** The current school's settings; tenant-filtered, so there is at most one. */
    Optional<FeeSettings> findFirstByOrderByIdAsc();
}
