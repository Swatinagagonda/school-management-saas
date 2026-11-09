package com.schoolmanagement.platform.subscription;

import com.schoolmanagement.platform.school.School;
import com.schoolmanagement.platform.settings.PlatformSettingsService;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Whether a school may still change things (owner, 2026-11-07): after its
 * plan ends and the grace days pass it is read-only -- it can sign in, view
 * and download, and change nothing. Used by the request check and by the
 * scheduled jobs, so a read-only school is not changed in the background
 * either. Data is never deleted.
 */
@Component
public class SubscriptionGate {

    private final PlatformSettingsService settings;

    public SubscriptionGate(PlatformSettingsService settings) {
        this.settings = settings;
    }

    public SubscriptionState stateOf(School school) {
        return SubscriptionState.of(school, LocalDate.now(SubscriptionState.zone(school)), settings.current().getGraceDays());
    }

    /** False for the demo school too, so the nightly jobs (late fees, messages) never touch it. */
    public boolean permitsWrites(School school) {
        return !school.isDemo() && school.getStatus().permitsWrites() && stateOf(school).permitsWrites();
    }
}
