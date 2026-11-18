package com.schoolmanagement.platform.settings;

import org.springframework.data.jpa.repository.JpaRepository;

/** The one row of platform settings. Only {@link PlatformSettingsService} uses it. */
interface PlatformSettingsRepository extends JpaRepository<PlatformSettings, Short> {
}
