package com.schoolmanagement.tenant;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Tells Hibernate which tenant the current operation belongs to.
 *
 * <p>This is the bridge between {@link TenantContext} and the {@code @TenantId}
 * filtering on {@link TenantAware}. Without it Hibernate would not know what
 * to substitute, and the annotation would do nothing at all.
 *
 * <p>Also implements {@link HibernatePropertiesCustomizer} so it registers
 * itself: Spring Boot does not pick up a {@code CurrentTenantIdentifierResolver}
 * bean automatically, and a resolver that is never wired in fails silently --
 * queries simply come back unfiltered.
 */
@Component
public class TenantIdentifierResolver
        implements CurrentTenantIdentifierResolver<Long>, HibernatePropertiesCustomizer {

    /**
     * Never returns null: Hibernate requires a value, and null would disable
     * filtering. {@link TenantContext#NO_TENANT} matches no row, so an
     * unscoped query returns nothing rather than everything.
     */
    @Override
    public Long resolveCurrentTenantIdentifier() {
        return TenantContext.getOrNoTenant();
    }

    /**
     * False because a single request may legitimately change tenant -- school
     * registration switches into the school it has just created. Validating
     * would reject that as a tenant mismatch.
     */
    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }

    @Override
    public void customize(Map<String, Object> hibernateProperties) {
        hibernateProperties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
    }
}
