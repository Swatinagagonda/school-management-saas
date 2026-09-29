package com.schoolmanagement.attendance.staff;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface StaffCheckinSettingsRepository extends JpaRepository<StaffCheckinSettings, Long> {

    /** The current school's settings; tenant-filtered, so there is at most one. */
    Optional<StaffCheckinSettings> findFirstByOrderByIdAsc();
}
