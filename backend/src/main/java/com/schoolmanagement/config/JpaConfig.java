package com.schoolmanagement.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.util.Optional;

/**
 * Enables automatic population of the audit columns on {@code BaseEntity}.
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorAware")
public class JpaConfig {

    /**
     * Supplies the value for {@code createdBy} / {@code updatedBy}.
     *
     * <p>There is no authentication yet, so every write is attributed to
     * "system". PHASE 3 replaces this body with a lookup of the authenticated
     * principal from the Spring Security context.
     *
     * <p>This is real, working behaviour rather than a stub: the audit columns
     * are genuinely populated today. Only the value becomes more specific once
     * users exist.
     */
    @Bean
    public AuditorAware<String> auditorAware() {
        return () -> Optional.of("system");
    }
}
