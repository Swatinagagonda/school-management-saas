package com.schoolmanagement.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on background jobs (the nightly late-fee run).
 *
 * <p>Switched off in the test profile with {@code app.scheduling.enabled:
 * false}, so a job can never fire in the middle of a test and change the
 * invoices it is checking. Tests call the job's method directly instead.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
