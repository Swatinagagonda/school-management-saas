package com.schoolmanagement.attendance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** At most one row per school; a unique constraint enforces that. */
public interface AttendanceSettingsRepository extends JpaRepository<AttendanceSettings, Long> {

    /**
     * The caller's settings, if the school has ever saved any.
     *
     * <p>No parameter: the tenant filter already restricts this to one school,
     * so "find the only row" is the whole query.
     */
    Optional<AttendanceSettings> findFirstBy();
}
