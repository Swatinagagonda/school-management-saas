package com.schoolmanagement.payroll;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PayrollSettingsRepository extends JpaRepository<PayrollSettings, Long> {

    /** The current school's settings; tenant-filtered, so there is at most one. */
    Optional<PayrollSettings> findFirstByOrderByIdAsc();
}
