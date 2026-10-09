package com.schoolmanagement.finance.online;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GatewaySettingsRepository extends JpaRepository<GatewaySettings, Long> {

    /** The current school's settings; tenant-filtered, so there is at most one. */
    Optional<GatewaySettings> findFirstByOrderByIdAsc();
}
