package com.schoolmanagement.tenant;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Publishes the current tenant to PostgreSQL so row-level security can see it.
 *
 * <p>This is what makes isolation LAYER 4 work. The policies in
 * {@code V5__tenant_isolation.sql} compare {@code school_id} against
 * {@code current_setting('app.current_school')}, and something has to set that
 * value on the connection.
 *
 * <p>Two details matter and are easy to get wrong:
 *
 * <ol>
 *   <li><strong>{@code set_config(..., true)} is transaction-scoped</strong> --
 *       the {@code true} is {@code is_local}. Connections are pooled and
 *       reused, so a session-scoped setting would survive into the next
 *       request that borrowed the same connection and hand it the previous
 *       tenant's data. That is a cross-tenant leak caused purely by a boolean.</li>
 *   <li><strong>The value is bound as a parameter</strong>, not concatenated.
 *       It is a Long, so injection is not possible here, but the habit is what
 *       keeps it true everywhere.</li>
 * </ol>
 *
 * <p>When no tenant is set, nothing is published. The policies then compare
 * against NULL and match no rows, so the failure mode is an empty result
 * rather than someone else's data.
 */
public class TenantAwareTransactionManager extends JpaTransactionManager {

    private static final Logger log = LoggerFactory.getLogger(TenantAwareTransactionManager.class);

    public TenantAwareTransactionManager(EntityManagerFactory entityManagerFactory) {
        super(entityManagerFactory);
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        super.doBegin(transaction, definition);

        if (!TenantContext.isSet()) {
            return;
        }

        Long schoolId = TenantContext.getOrNoTenant();
        EntityManagerFactory emf = obtainEntityManagerFactory();
        Object resource = TransactionSynchronizationManager.getResource(emf);

        if (!(resource instanceof EntityManagerHolder holder)) {
            return;
        }

        EntityManager entityManager = holder.getEntityManager();
        try {
            entityManager
                    .createNativeQuery("SELECT set_config('app.current_school', :schoolId, true)")
                    .setParameter("schoolId", String.valueOf(schoolId))
                    .getSingleResult();
        } catch (RuntimeException e) {
            // Failing to publish the tenant must not be silent: it would leave
            // RLS comparing against NULL, which looks like "no data" rather
            // than like a bug.
            log.error("Could not publish tenant {} to the database session; "
                    + "row-level security will match no rows", schoolId, e);
            throw e;
        }

        // The campus limit (owner, 2026-12-01: "Admin of" one campus), the one central place: the campus a branch
        // admin is limited to is published beside the school, transaction-scoped in the same way, and the campus
        // rules in the database (V70 onwards) narrow what they see. Nobody else has a campus, so nothing is set.
        Long campusId = signedInCampus(schoolId);
        if (campusId != null) {
            entityManager
                    .createNativeQuery("SELECT set_config('app.current_campus', :campusId, true)")
                    .setParameter("campusId", String.valueOf(campusId))
                    .getSingleResult();
        }
    }

    /** The signed-in person's campus, when they are limited to one in this school; otherwise null. */
    private static Long signedInCampus(Long schoolId) {
        org.springframework.security.core.Authentication auth =
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof com.schoolmanagement.security.UserPrincipal principal
                && principal.getCampusId() != null && java.util.Objects.equals(principal.getSchoolId(), schoolId)) {
            return principal.getCampusId();
        }
        return null;
    }
}
