package com.schoolmanagement.config;

import com.schoolmanagement.tenant.TenantAwareTransactionManager;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Replaces the default JPA transaction manager with one that publishes the
 * current tenant to the database session.
 *
 * <p>Marked {@code @Primary} so it wins over the manager Spring Boot
 * auto-configures. Without this, the PostgreSQL row-level security policies
 * would never see a tenant and would match no rows -- the application would
 * appear to have lost all its data.
 */
@Configuration
public class TenantConfig {

    @Bean
    @Primary
    public PlatformTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new TenantAwareTransactionManager(entityManagerFactory);
    }
}
