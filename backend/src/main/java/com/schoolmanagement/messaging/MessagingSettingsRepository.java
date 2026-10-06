package com.schoolmanagement.messaging;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MessagingSettingsRepository extends JpaRepository<MessagingSettings, Long> {

    /** The current school's settings; tenant-filtered, so there is at most one. */
    Optional<MessagingSettings> findFirstByOrderByIdAsc();
}
