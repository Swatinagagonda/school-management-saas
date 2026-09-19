package com.schoolmanagement.tenant;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * The tenant the current request belongs to. Isolation LAYER 2.
 *
 * <p>Populated from the verified JWT claim by {@code TenantContextFilter}, and
 * read by Hibernate's tenant resolver and by the transaction manager that sets
 * the PostgreSQL session variable.
 *
 * <p><strong>The value never comes from a header, query parameter or request
 * body.</strong> The moment a tenant id is client-supplied, every endpoint
 * needs its own ownership check, and one of them will eventually be forgotten.
 *
 * <p>Uses a ThreadLocal, which servlet containers pool and reuse. Leaving a
 * value behind would hand the next request the previous tenant's data, so the
 * filter clears it in a {@code finally} block and {@link #runAs} restores the
 * previous value rather than clearing blindly.
 */
public final class TenantContext {

    /**
     * Used when no tenant is set.
     *
     * <p>A real school id is never negative, so any tenant-filtered query run
     * without a context matches nothing. Failing closed matters: the
     * alternative -- treating "no tenant" as "all tenants" -- turns a missing
     * filter into a cross-tenant leak.
     */
    public static final Long NO_TENANT = -1L;

    private static final ThreadLocal<Long> CURRENT_SCHOOL = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(Long schoolId) {
        CURRENT_SCHOOL.set(schoolId);
    }

    public static Optional<Long> get() {
        return Optional.ofNullable(CURRENT_SCHOOL.get());
    }

    /** The current tenant, or {@link #NO_TENANT} if none is set. */
    public static Long getOrNoTenant() {
        Long schoolId = CURRENT_SCHOOL.get();
        return schoolId == null ? NO_TENANT : schoolId;
    }

    /**
     * The current tenant, or an exception.
     *
     * <p>For code paths that are meaningless without a tenant. Throwing beats
     * silently operating on nothing.
     */
    public static Long require() {
        Long schoolId = CURRENT_SCHOOL.get();
        if (schoolId == null || NO_TENANT.equals(schoolId)) {
            throw new IllegalStateException(
                    "No tenant in context. This operation must run inside a tenant-scoped request.");
        }
        return schoolId;
    }

    public static boolean isSet() {
        Long schoolId = CURRENT_SCHOOL.get();
        return schoolId != null && !NO_TENANT.equals(schoolId);
    }

    public static void clear() {
        CURRENT_SCHOOL.remove();
    }

    /**
     * Runs an action as a given tenant, restoring the previous value afterwards.
     *
     * <p>Needed by flows that create a tenant and then immediately populate it
     * -- school registration creates the school, then its campus and academic
     * session, and those writes must be attributed to the new school even
     * though the caller was not authenticated as anyone.
     */
    public static <T> T runAs(Long schoolId, Supplier<T> action) {
        Long previous = CURRENT_SCHOOL.get();
        try {
            CURRENT_SCHOOL.set(schoolId);
            return action.get();
        } finally {
            if (previous == null) {
                CURRENT_SCHOOL.remove();
            } else {
                CURRENT_SCHOOL.set(previous);
            }
        }
    }

    public static void runAs(Long schoolId, Runnable action) {
        runAs(schoolId, () -> {
            action.run();
            return null;
        });
    }
}
