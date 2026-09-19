package com.schoolmanagement.support;

import com.schoolmanagement.config.JpaConfig;
import com.schoolmanagement.config.TenantConfig;
import com.schoolmanagement.tenant.TenantIdentifierResolver;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Runs a repository test against the <strong>real PostgreSQL</strong> test
 * database rather than an in-memory substitute.
 *
 * <p>{@code @DataJpaTest} would normally swap in an embedded database. That
 * would make these tests worthless for our purposes: an embedded database does
 * not enforce our CHECK constraints, does not have {@code JSONB} or
 * {@code gen_random_uuid()}, and -- critically for Phase 4 -- has no row-level
 * security. A test that passes against a different engine than production
 * proves very little.
 *
 * <p>{@code replace = NONE} keeps the configured datasource, which the
 * {@code test} profile points at {@code school_management_test}.
 *
 * <p>Each test method runs in a transaction that is rolled back afterwards, so
 * tests do not see one another's data.
 *
 * <p>Three configurations are imported explicitly, because
 * {@code @DataJpaTest} is a <em>slice</em>: it loads only JPA infrastructure,
 * not arbitrary {@code @Configuration} classes.
 *
 * <ul>
 *   <li>{@code JpaConfig} -- without it {@code @EnableJpaAuditing} and the
 *       {@code AuditorAware} bean never activate, and every insert fails on a
 *       null {@code created_at}.</li>
 *   <li>{@code TenantIdentifierResolver} -- entities extending
 *       {@code TenantAware} carry {@code @TenantId}, so Hibernate refuses to
 *       build a SessionFactory at all without a resolver:
 *       "SessionFactory configured for multi-tenancy, but no tenant identifier
 *       specified".</li>
 *   <li>{@code TenantConfig} -- supplies the transaction manager that
 *       publishes the tenant to the PostgreSQL session, so row-level security
 *       behaves in tests exactly as it does in production.</li>
 * </ul>
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JpaConfig.class, TenantConfig.class, TenantIdentifierResolver.class})
@ActiveProfiles("test")
public @interface PostgresDataJpaTest {
}
