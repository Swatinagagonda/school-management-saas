package com.schoolmanagement.platform.settings;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and changes the one row of platform settings, made by migration V52. */
@Service
public class PlatformSettingsService {

    private final PlatformSettingsRepository repository;

    public PlatformSettingsService(PlatformSettingsRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PlatformSettings current() {
        return repository.findById((short) 1)
                .orElseThrow(() -> new IllegalStateException("platform_settings has no row; migration V52 did not run"));
    }

    @Transactional
    public PlatformSettings change(int trialDays, int graceDays, int warningDays, String by) {
        PlatformSettings settings = current();
        settings.change(trialDays, graceDays, warningDays, by);
        return repository.save(settings);
    }
}
